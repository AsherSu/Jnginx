package com.jnginx.handler;

import com.jnginx.config.LocationConfig;
import com.jnginx.config.ServerBlockConfig;
import com.jnginx.upstream.UpstreamManager;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.buffer.Unpooled;
import io.netty.util.CharsetUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

public class RequestDispatcher extends SimpleChannelInboundHandler<FullHttpRequest> {
    private static final Logger log = LoggerFactory.getLogger(RequestDispatcher.class);

    private final List<ServerBlockConfig> serverBlocks;
    private final UpstreamManager upstreamManager;

    public RequestDispatcher(List<ServerBlockConfig> serverBlocks, UpstreamManager upstreamManager) {
        // autoRelease = false: downstream handlers need the request
        super(false);
        this.serverBlocks = serverBlocks;
        this.upstreamManager = upstreamManager;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        String host = extractHost(request);
        ServerBlockConfig serverBlock = matchServerBlock(host);

        if (serverBlock == null) {
            sendError(ctx, HttpResponseStatus.NOT_FOUND, "No matching server block");
            request.release();
            return;
        }

        String uri = extractPath(request.uri());
        LocationConfig location = matchLocation(serverBlock, uri);

        if (location == null) {
            sendError(ctx, HttpResponseStatus.NOT_FOUND, "No matching location");
            request.release();
            return;
        }

        // Handle explicit return directive
        if (location.getReturnCode() > 0) {
            handleReturn(ctx, location, request);
            request.release();
            return;
        }

        if (location.getProxyPass() != null) {
            String clientIp = getClientIp(ctx);
            ReverseProxyHandler proxyHandler = new ReverseProxyHandler(
                    upstreamManager, location, clientIp);
            proxyHandler.proxy(ctx, request);
        } else if (location.getRoot() != null) {
            StaticFileHandler.serve(ctx, request, location);
        } else {
            sendError(ctx, HttpResponseStatus.INTERNAL_SERVER_ERROR, "Location misconfigured");
            request.release();
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("Unhandled exception in pipeline: {}", cause.getMessage(), cause);
        sendError(ctx, HttpResponseStatus.INTERNAL_SERVER_ERROR, "Internal server error");
        ctx.close();
    }

    // -------------------------------------------------------------------------
    // Virtual host matching
    // -------------------------------------------------------------------------

    private ServerBlockConfig matchServerBlock(String host) {
        // Exact match first
        for (ServerBlockConfig block : serverBlocks) {
            if (block.getServerName().equals(host)) {
                return block;
            }
        }
        // Wildcard "_" default
        for (ServerBlockConfig block : serverBlocks) {
            if ("_".equals(block.getServerName())) {
                return block;
            }
        }
        // Fall back to first block
        return serverBlocks.isEmpty() ? null : serverBlocks.get(0);
    }

    // -------------------------------------------------------------------------
    // Location matching: regex > longest prefix
    // -------------------------------------------------------------------------

    private LocationConfig matchLocation(ServerBlockConfig block, String path) {
        LocationConfig regexMatch = null;
        LocationConfig prefixMatch = null;
        int longestPrefix = -1;

        for (LocationConfig loc : block.getLocations()) {
            if (loc.isRegex()) {
                if (regexMatch == null && Pattern.matches(loc.getPath(), path)) {
                    regexMatch = loc;
                }
            } else {
                if (path.startsWith(loc.getPath())) {
                    int len = loc.getPath().length();
                    if (len > longestPrefix) {
                        longestPrefix = len;
                        prefixMatch = loc;
                    }
                }
            }
        }

        return regexMatch != null ? regexMatch : prefixMatch;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private String extractHost(FullHttpRequest request) {
        String hostHeader = request.headers().get(HttpHeaderNames.HOST);
        if (hostHeader == null) return "_";
        // Strip port if present
        int colon = hostHeader.lastIndexOf(':');
        return colon >= 0 ? hostHeader.substring(0, colon) : hostHeader;
    }

    private String extractPath(String uri) {
        int q = uri.indexOf('?');
        return q >= 0 ? uri.substring(0, q) : uri;
    }

    private String getClientIp(ChannelHandlerContext ctx) {
        InetSocketAddress addr = (InetSocketAddress) ctx.channel().remoteAddress();
        return addr != null ? addr.getAddress().getHostAddress() : "unknown";
    }

    private void handleReturn(ChannelHandlerContext ctx, LocationConfig loc, FullHttpRequest req) {
        HttpResponseStatus status = HttpResponseStatus.valueOf(loc.getReturnCode());
        String body = loc.getReturnBody() != null ? loc.getReturnBody() : status.reasonPhrase().toString();
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, status,
                Unpooled.copiedBuffer(body, CharsetUtil.UTF_8));
        response.headers()
                .set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8")
                .set(HttpHeaderNames.CONTENT_LENGTH, response.content().readableBytes());
        if (loc.getReturnCode() >= 300 && loc.getReturnCode() < 400 && loc.getReturnBody() != null) {
            response.headers().set(HttpHeaderNames.LOCATION, loc.getReturnBody());
        }
        ctx.writeAndFlush(response);
    }

    static void sendError(ChannelHandlerContext ctx, HttpResponseStatus status, String message) {
        String body = "<html><body><h1>" + status.code() + " " + status.reasonPhrase()
                + "</h1><p>" + message + "</p></body></html>";
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, status,
                Unpooled.copiedBuffer(body, CharsetUtil.UTF_8));
        response.headers()
                .set(HttpHeaderNames.CONTENT_TYPE, "text/html; charset=UTF-8")
                .set(HttpHeaderNames.CONTENT_LENGTH, response.content().readableBytes());
        ctx.writeAndFlush(response);
    }
}
