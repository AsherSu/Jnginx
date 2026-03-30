package com.jnginx.upstream;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class UpstreamNode {
    private final String host;
    private final int port;
    private final int weight;
    private final AtomicBoolean healthy = new AtomicBoolean(true);
    private final AtomicInteger activeConnections = new AtomicInteger(0);

    public UpstreamNode(String host, int port, int weight) {
        this.host = host;
        this.port = port;
        this.weight = Math.max(1, weight);
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
    public int getWeight() { return weight; }

    public boolean isHealthy() { return healthy.get(); }
    public void setHealthy(boolean healthy) { this.healthy.set(healthy); }

    public int getActiveConnections() { return activeConnections.get(); }
    public int incrementActiveConnections() { return activeConnections.incrementAndGet(); }
    public int decrementActiveConnections() { return activeConnections.decrementAndGet(); }

    @Override
    public String toString() {
        return host + ":" + port + "(weight=" + weight + ",active=" + activeConnections + ",healthy=" + healthy + ")";
    }
}
