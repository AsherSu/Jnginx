package com.jnginx.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JnginxConfig {
    private int workerThreads = Runtime.getRuntime().availableProcessors() * 2;
    private Map<String, UpstreamConfig> upstreams = new HashMap<>();
    private List<ServerBlockConfig> servers = new ArrayList<>();

    public int getWorkerThreads() { return workerThreads; }
    public void setWorkerThreads(int workerThreads) { this.workerThreads = workerThreads; }

    public Map<String, UpstreamConfig> getUpstreams() { return upstreams; }
    public void setUpstreams(Map<String, UpstreamConfig> upstreams) { this.upstreams = upstreams; }

    public List<ServerBlockConfig> getServers() { return servers; }
    public void setServers(List<ServerBlockConfig> servers) { this.servers = servers; }
}
