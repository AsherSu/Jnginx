package com.jnginx.server;

import com.jnginx.config.JnginxConfig;
import com.jnginx.config.ServerBlockConfig;
import com.jnginx.config.SslConfig;
import com.jnginx.handler.AccessLogHandler;
import com.jnginx.handler.GzipHandler;
import com.jnginx.handler.RateLimitHandler;
import com.jnginx.handler.RequestDispatcher;
import com.jnginx.upstream.UpstreamManager;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.stream.ChunkedWriteHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.KeyManagerFactory;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.util.List;

public class HttpChannelInitializer extends ChannelInitializer<SocketChannel> {
    private static final Logger log = LoggerFactory.getLogger(HttpChannelInitializer.class);

    private static final int MAX_CONTENT_LENGTH = 64 * 1024 * 1024; // 64 MB

    private final List<ServerBlockConfig> serverBlocks;
    private final UpstreamManager upstreamManager;
    private final JnginxConfig config;
    private final SslContext sslContext;

    public HttpChannelInitializer(
            List<ServerBlockConfig> serverBlocks,
            UpstreamManager upstreamManager,
            JnginxConfig config) {
        this.serverBlocks = serverBlocks;
        this.upstreamManager = upstreamManager;
        this.config = config;
        this.sslContext = buildSslContext(serverBlocks);
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        ChannelPipeline pipeline = ch.pipeline();

        // SSL termination (optional)
        if (sslContext != null) {
            pipeline.addLast("ssl", sslContext.newHandler(ch.alloc()));
        }

        // HTTP codec
        pipeline.addLast("http-codec", new HttpServerCodec());
        pipeline.addLast("http-aggregator", new HttpObjectAggregator(MAX_CONTENT_LENGTH));

        // Chunked file transfer support
        pipeline.addLast("chunked-writer", new ChunkedWriteHandler());

        // Gzip compression
        pipeline.addLast("gzip", new GzipHandler());

        // Rate limiting
        pipeline.addLast("rate-limit", new RateLimitHandler());

        // Access log
        pipeline.addLast("access-log", new AccessLogHandler());

        // Main request dispatcher
        pipeline.addLast("dispatcher", new RequestDispatcher(serverBlocks, upstreamManager));
    }

    private SslContext buildSslContext(List<ServerBlockConfig> serverBlocks) {
        // Use the first server block that has SSL configured
        for (ServerBlockConfig block : serverBlocks) {
            if (block.isSslEnabled()) {
                SslConfig ssl = block.getSsl();
                try {
                    String certPath = ssl.getCert();
                    String password = ssl.getPassword() != null ? ssl.getPassword() : "";

                    if (certPath != null && certPath.endsWith(".jks")) {
                        // JKS keystore
                        KeyStore ks = KeyStore.getInstance("JKS");
                        try (FileInputStream fis = new FileInputStream(certPath)) {
                            ks.load(fis, password.toCharArray());
                        }
                        KeyManagerFactory kmf = KeyManagerFactory.getInstance(
                                KeyManagerFactory.getDefaultAlgorithm());
                        kmf.init(ks, password.toCharArray());
                        return SslContextBuilder.forServer(kmf).build();
                    } else if (certPath != null && ssl.getKey() != null) {
                        // PEM certificate + private key
                        return SslContextBuilder.forServer(
                                new java.io.File(certPath),
                                new java.io.File(ssl.getKey())
                        ).build();
                    }
                } catch (Exception e) {
                    log.error("Failed to initialize SSL context: {}", e.getMessage(), e);
                }
            }
        }
        return null;
    }
}
