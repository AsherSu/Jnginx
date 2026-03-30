package com.jnginx.upstream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class HealthChecker {
    private static final Logger log = LoggerFactory.getLogger(HealthChecker.class);

    private static final int CONNECT_TIMEOUT_MS = 2000;

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "health-checker");
                t.setDaemon(true);
                return t;
            });

    /**
     * Schedule periodic TCP health checks for a list of nodes.
     *
     * @param nodes    nodes to check
     * @param intervalMs check interval in milliseconds
     */
    public void schedule(List<UpstreamNode> nodes, long intervalMs) {
        scheduler.scheduleAtFixedRate(
                () -> nodes.forEach(this::checkNode),
                intervalMs, intervalMs, TimeUnit.MILLISECONDS);
    }

    private void checkNode(UpstreamNode node) {
        boolean reachable = tcpProbe(node.getHost(), node.getPort());
        boolean wasHealthy = node.isHealthy();
        node.setHealthy(reachable);

        if (wasHealthy && !reachable) {
            log.warn("Upstream node {} is DOWN", node);
        } else if (!wasHealthy && reachable) {
            log.info("Upstream node {} is UP again", node);
        }
    }

    private boolean tcpProbe(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public void shutdown() {
        scheduler.shutdownNow();
    }
}
