package com.jnginx;

import com.jnginx.config.ConfigLoader;
import com.jnginx.config.JnginxConfig;
import com.jnginx.handler.RateLimitHandler;
import com.jnginx.server.HttpServer;
import com.jnginx.upstream.UpstreamManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JNginx {
    private static final Logger log = LoggerFactory.getLogger(JNginx.class);

    public static void main(String[] args) throws Exception {
        String configPath = args.length > 0 ? args[0] : "jnginx.yaml";

        log.info("Starting Jnginx with config: {}", configPath);

        JnginxConfig config = ConfigLoader.load(configPath);

        UpstreamManager upstreamManager = new UpstreamManager();
        upstreamManager.init(config.getUpstreams());

        HttpServer server = new HttpServer(config, upstreamManager);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutdown signal received");
            server.shutdown();
            upstreamManager.shutdown();
        }, "shutdown-hook"));

        server.start();
        log.info("Jnginx started successfully");
        server.awaitShutdown();
    }
}
