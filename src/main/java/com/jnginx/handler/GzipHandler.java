package com.jnginx.handler;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.http.*;

import java.io.IOException;
import java.util.zip.GZIPOutputStream;

/**
 * Intercepts outbound FullHttpResponse objects and compresses the body with
 * gzip when the client signals acceptance via Accept-Encoding and the
 * response content-type is compressible.
 */
@io.netty.channel.ChannelHandler.Sharable
public class GzipHandler extends ChannelDuplexHandler {
    // Per-channel storage of the inbound Accept-Encoding value
    private static final io.netty.util.AttributeKey<String> ACCEPT_ENCODING_KEY =
            io.netty.util.AttributeKey.valueOf("AcceptEncoding");

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof FullHttpRequest) {
            FullHttpRequest request = (FullHttpRequest) msg;
            String ae = request.headers().get(HttpHeaderNames.ACCEPT_ENCODING);
            ctx.channel().attr(ACCEPT_ENCODING_KEY).set(ae != null ? ae : "");
        }
        super.channelRead(ctx, msg);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!(msg instanceof FullHttpResponse)) {
            super.write(ctx, msg, promise);
            return;
        }

        FullHttpResponse response = (FullHttpResponse) msg;
        String acceptEncoding = ctx.channel().attr(ACCEPT_ENCODING_KEY).get();

        if (!shouldCompress(response, acceptEncoding)) {
            super.write(ctx, msg, promise);
            return;
        }

        ByteBuf compressed = compress(ctx, response.content());
        FullHttpResponse compressedResponse = new DefaultFullHttpResponse(
                response.protocolVersion(), response.status(), compressed);
        compressedResponse.headers().set(response.headers());
        compressedResponse.headers()
                .set(HttpHeaderNames.CONTENT_ENCODING, "gzip")
                .set(HttpHeaderNames.CONTENT_LENGTH, compressed.readableBytes())
                .remove(HttpHeaderNames.TRANSFER_ENCODING);
        response.release();

        super.write(ctx, compressedResponse, promise);
    }

    private boolean shouldCompress(FullHttpResponse response, String acceptEncoding) {
        if (acceptEncoding == null || !acceptEncoding.contains("gzip")) return false;
        if (!response.status().equals(HttpResponseStatus.OK)
                && !response.status().equals(HttpResponseStatus.PARTIAL_CONTENT)) return false;
        if (response.content().readableBytes() < 256) return false; // not worth compressing tiny responses

        String contentType = response.headers().get(HttpHeaderNames.CONTENT_TYPE);
        return MimeTypes.isCompressible(contentType);
    }

    private ByteBuf compress(ChannelHandlerContext ctx, ByteBuf source) throws IOException {
        ByteBuf out = ctx.alloc().buffer();
        try (ByteBufOutputStream bbos = new ByteBufOutputStream(out);
             GZIPOutputStream gzip = new GZIPOutputStream(bbos)) {
            byte[] bytes = new byte[source.readableBytes()];
            source.getBytes(source.readerIndex(), bytes);
            gzip.write(bytes);
        }
        return out;
    }
}
