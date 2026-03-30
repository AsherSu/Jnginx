package com.jnginx.config;

import java.util.ArrayList;
import java.util.List;

public class UpstreamConfig {
    private String strategy = "round_robin";
    private long healthCheckInterval = 5000;
    private List<ServerNodeConfig> servers = new ArrayList<>();

    public String getStrategy() { return strategy; }
    public void setStrategy(String strategy) { this.strategy = strategy; }

    public long getHealthCheckInterval() { return healthCheckInterval; }
    public void setHealthCheckInterval(long healthCheckInterval) {
        this.healthCheckInterval = healthCheckInterval;
    }

    public List<ServerNodeConfig> getServers() { return servers; }
    public void setServers(List<ServerNodeConfig> servers) { this.servers = servers; }
}
