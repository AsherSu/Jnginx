package com.jnginx.handler;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Logs each request/response pair in nginx combined log format:
 * $remote_addr - - [$time_local] "$request" $status $body_bytes_sent "$http_referer" "$http_user_agent"
 */
@io.netty.channel.ChannelHandler.Sharable
public class AccessLogHandler extends ChannelDuplexHandler {
    private static final Logger accessLog = LoggerFactory.getLogger("access");
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z");

    // Per-channel request snapshot for correlation with the response
    private static final io.netty.util.AttributeKey<RequestSnapshot> SNAPSHOT_KEY =
            io.netty.util.AttributeKey.valueOf("RequestSnapshot");

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof FullHttpRequest) {
            FullHttpRequest req = (FullHttpRequest) msg;
            RequestSnapshot snap = new RequestSnapshot();
            snap.method = req.method().name();
            snap.uri = req.uri();
            snap.protocol = req.protocolVersion().text();
            snap.remoteIp = getClientIp(ctx);
            snap.referer = req.headers().get(HttpHeaderNames.REFERER, "-");
            snap.userAgent = req.headers().get(HttpHeaderNames.USER_AGENT, "-");
            snap.timeLocal = ZonedDateTime.now().format(DATE_FMT);
            ctx.channel().attr(SNAPSHOT_KEY).set(snap);
        }
        super.channelRead(ctx, msg);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (msg instanceof HttpResponse) {
            HttpResponse response = (HttpResponse) msg;
            RequestSnapshot snap = ctx.channel().attr(SNAPSHOT_KEY).get();
            if (snap != null) {
                int status = response.status().code();
                String bodyBytes = response.headers().contains(HttpHeaderNames.CONTENT_LENGTH)
                        ? response.headers().get(HttpHeaderNames.CONTENT_LENGTH)
                        : "-";
                accessLog.info("{} - - [{}] \"{} {} {}\" {} {} \"{}\" \"{}\"",
                        snap.remoteIp, snap.timeLocal,
                        snap.method, snap.uri, snap.protocol,
                        status, bodyBytes,
                        snap.referer, snap.userAgent);
            }
        }
        super.write(ctx, msg, promise);
    }

    private String getClientIp(ChannelHandlerContext ctx) {
        InetSocketAddress addr = (InetSocketAddress) ctx.channel().remoteAddress();
        return addr != null ? addr.getAddress().getHostAddress() : "-";
    }

    private static class RequestSnapshot {
        String remoteIp;
        String timeLocal;
        String method;
        String uri;
        String protocol;
        String referer;
        String userAgent;
    }
}
