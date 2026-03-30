package com.jnginx.server;

import com.jnginx.config.JnginxConfig;
import com.jnginx.config.ServerBlockConfig;
import com.jnginx.upstream.UpstreamManager;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class HttpServer {
    private static final Logger log = LoggerFactory.getLogger(HttpServer.class);

    private final JnginxConfig config;
    private final UpstreamManager upstreamManager;
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private final List<Channel> serverChannels = new ArrayList<>();

    public HttpServer(JnginxConfig config, UpstreamManager upstreamManager) {
        this.config = config;
        this.upstreamManager = upstreamManager;
    }

    public void start() throws InterruptedException {
        bossGroup = new NioEventLoopGroup(1);
        workerGroup = new NioEventLoopGroup(config.getWorkerThreads());

        // Group server blocks by listen port
        Map<Integer, List<ServerBlockConfig>> portToServers = config.getServers().stream()
                .collect(Collectors.groupingBy(ServerBlockConfig::getListen));

        for (Map.Entry<Integer, List<ServerBlockConfig>> entry : portToServers.entrySet()) {
            int port = entry.getKey();
            List<ServerBlockConfig> serverBlocks = entry.getValue();

            HttpChannelInitializer initializer = new HttpChannelInitializer(
                    serverBlocks, upstreamManager, config
            );

            ServerBootstrap bootstrap = new ServerBootstrap()
                    .group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(initializer)
                    .option(ChannelOption.SO_BACKLOG, 1024)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childOption(ChannelOption.TCP_NODELAY, true);

            ChannelFuture future = bootstrap.bind(port).sync();
            serverChannels.add(future.channel());
            boolean ssl = serverBlocks.stream().anyMatch(ServerBlockConfig::isSslEnabled);
            log.info("Jnginx listening on {}:{}", ssl ? "https" : "http", port);
        }
    }

    public void awaitShutdown() throws InterruptedException {
        for (Channel ch : serverChannels) {
            ch.closeFuture().sync();
        }
    }

    public void shutdown() {
        log.info("Shutting down Jnginx...");
        serverChannels.forEach(Channel::close);
        if (bossGroup != null) bossGroup.shutdownGracefully();
        if (workerGroup != null) workerGroup.shutdownGracefully();
    }
}
