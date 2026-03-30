package com.jnginx.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpResponseStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Token-bucket rate limiter keyed by client IP.
 * Default: 100 requests/second per IP (configurable via static setter).
 * The bucket refills on each request by calculating elapsed time.
 */
public class RateLimitHandler extends ChannelInboundHandlerAdapter {
    private static final Logger log = LoggerFactory.getLogger(RateLimitHandler.class);

    // Global default limit: requests per second. 0 = disabled.
    private static volatile int globalLimitRps = 0;

    private static final ConcurrentHashMap<String, TokenBucket> BUCKETS = new ConcurrentHashMap<>();

    public static void setGlobalLimitRps(int rps) {
        globalLimitRps = rps;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof FullHttpRequest && globalLimitRps > 0) {
            String ip = getClientIp(ctx);
            TokenBucket bucket = BUCKETS.computeIfAbsent(ip, k -> new TokenBucket(globalLimitRps));

            if (!bucket.tryConsume()) {
                log.warn("Rate limit exceeded for IP: {}", ip);
                FullHttpRequest req = (FullHttpRequest) msg;
                RequestDispatcher.sendError(ctx, HttpResponseStatus.TOO_MANY_REQUESTS,
                        "Rate limit exceeded. Try again later.");
                req.release();
                return;
            }
        }
        super.channelRead(ctx, msg);
    }

    private String getClientIp(ChannelHandlerContext ctx) {
        InetSocketAddress addr = (InetSocketAddress) ctx.channel().remoteAddress();
        return addr != null ? addr.getAddress().getHostAddress() : "unknown";
    }

    // -------------------------------------------------------------------------
    // Token bucket implementation
    // -------------------------------------------------------------------------

    private static final class TokenBucket {
        private final int rps;
        private double tokens;
        private long lastRefillNanos;

        TokenBucket(int rps) {
            this.rps = rps;
            this.tokens = rps;
            this.lastRefillNanos = System.nanoTime();
        }

        synchronized boolean tryConsume() {
            refill();
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }

        private void refill() {
            long now = System.nanoTime();
            double elapsed = (now - lastRefillNanos) / 1_000_000_000.0;
            tokens = Math.min(rps, tokens + elapsed * rps);
            lastRefillNanos = now;
        }
    }
}
