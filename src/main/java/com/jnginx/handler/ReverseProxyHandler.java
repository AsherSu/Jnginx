package com.jnginx.handler;

import com.jnginx.config.LocationConfig;
import com.jnginx.upstream.UpstreamManager;
import com.jnginx.upstream.UpstreamNode;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.*;
import io.netty.util.CharsetUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.Map;

public class ReverseProxyHandler {
    private static final Logger log = LoggerFactory.getLogger(ReverseProxyHandler.class);

    private final UpstreamManager upstreamManager;
    private final LocationConfig location;
    private final String clientIp;

    public ReverseProxyHandler(UpstreamManager upstreamManager, LocationConfig location, String clientIp) {
        this.upstreamManager = upstreamManager;
        this.location = location;
        this.clientIp = clientIp;
    }

    public void proxy(ChannelHandlerContext ctx, FullHttpRequest inboundRequest) {
        String upstreamName = location.getProxyPass();
        UpstreamNode node = upstreamManager.select(upstreamName, clientIp);

        if (node == null) {
            log.warn("No healthy upstream nodes available for '{}'", upstreamName);
            RequestDispatcher.sendError(ctx, HttpResponseStatus.BAD_GATEWAY,
                    "No healthy upstream nodes for: " + upstreamName);
            inboundRequest.release();
            return;
        }

        node.incrementActiveConnections();

        // Build the outbound request
        FullHttpRequest outbound = buildOutboundRequest(inboundRequest, node);

        // Connect to upstream via Netty bootstrap
        Bootstrap bootstrap = new Bootstrap()
                .group(ctx.channel().eventLoop())
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<NioSocketChannel>() {
                    @Override
                    protected void initChannel(NioSocketChannel ch) {
                        ch.pipeline()
                                .addLast(new HttpClientCodec())
                                .addLast(new HttpObjectAggregator(64 * 1024 * 1024))
                                .addLast(new UpstreamResponseHandler(ctx, node));
                    }
                });

        bootstrap.connect(node.getHost(), node.getPort())
                .addListener((ChannelFutureListener) future -> {
                    if (future.isSuccess()) {
                        future.channel().writeAndFlush(outbound);
                    } else {
                        node.decrementActiveConnections();
                        log.error("Failed to connect to upstream {}:{} - {}",
                                node.getHost(), node.getPort(), future.cause().getMessage());
                        RequestDispatcher.sendError(ctx, HttpResponseStatus.BAD_GATEWAY,
                                "Upstream connection failed");
                        outbound.release();
                    }
                });
    }

    private FullHttpRequest buildOutboundRequest(FullHttpRequest original, UpstreamNode node) {
        FullHttpRequest copy = new DefaultFullHttpRequest(
                original.protocolVersion(),
                original.method(),
                original.uri(),
                original.content().copy());

        // Copy headers
        copy.headers().set(original.headers());

        // Rewrite Host header to point to upstream
        copy.headers().set(HttpHeaderNames.HOST, node.getHost() + ":" + node.getPort());

        // Append forwarding headers
        String existingForwardedFor = original.headers().get("X-Forwarded-For");
        String forwardedFor = existingForwardedFor != null
                ? existingForwardedFor + ", " + clientIp
                : clientIp;
        copy.headers().set("X-Forwarded-For", forwardedFor);
        copy.headers().set("X-Real-IP", clientIp);

        // Apply proxy_set_header overrides from config
        Map<String, String> customHeaders = location.getProxySetHeader();
        if (customHeaders != null) {
            customHeaders.forEach((k, v) -> {
                String resolved = "$remote_addr".equals(v) ? clientIp : v;
                copy.headers().set(k, resolved);
            });
        }

        return copy;
    }

    // -------------------------------------------------------------------------
    // Upstream response relay handler
    // -------------------------------------------------------------------------

    private static class UpstreamResponseHandler extends SimpleChannelInboundHandler<FullHttpResponse> {
        private final ChannelHandlerContext clientCtx;
        private final UpstreamNode node;

        UpstreamResponseHandler(ChannelHandlerContext clientCtx, UpstreamNode node) {
            this.clientCtx = clientCtx;
            this.node = node;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, FullHttpResponse upstreamResponse) {
            node.decrementActiveConnections();

            // Forward upstream response to the client
            FullHttpResponse clientResponse = new DefaultFullHttpResponse(
                    upstreamResponse.protocolVersion(),
                    upstreamResponse.status(),
                    upstreamResponse.content().copy());
            clientResponse.headers().set(upstreamResponse.headers());
            clientResponse.headers().set(HttpHeaderNames.SERVER, "Jnginx");
            clientResponse.headers().set(HttpHeaderNames.CONTENT_LENGTH,
                    clientResponse.content().readableBytes());

            clientCtx.writeAndFlush(clientResponse);
            ctx.close();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            node.decrementActiveConnections();
            log.error("Upstream connection error: {}", cause.getMessage());
            RequestDispatcher.sendError(clientCtx, HttpResponseStatus.BAD_GATEWAY,
                    "Upstream error: " + cause.getMessage());
            ctx.close();
        }
    }
}
