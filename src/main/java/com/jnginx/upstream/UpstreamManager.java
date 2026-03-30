package com.jnginx.upstream;

import com.jnginx.config.ServerNodeConfig;
import com.jnginx.config.UpstreamConfig;
import com.jnginx.upstream.lb.IpHashBalancer;
import com.jnginx.upstream.lb.LeastConnBalancer;
import com.jnginx.upstream.lb.LoadBalancer;
import com.jnginx.upstream.lb.RoundRobinBalancer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UpstreamManager {
    private static final Logger log = LoggerFactory.getLogger(UpstreamManager.class);

    /** upstream name -> load balancer */
    private final Map<String, LoadBalancer> balancers = new HashMap<>();
    /** upstream name -> nodes list */
    private final Map<String, List<UpstreamNode>> nodesMap = new HashMap<>();

    private final HealthChecker healthChecker = new HealthChecker();

    public void init(Map<String, UpstreamConfig> upstreamConfigs) {
        if (upstreamConfigs == null) return;

        upstreamConfigs.forEach((name, cfg) -> {
            List<UpstreamNode> nodes = new ArrayList<>();
            for (ServerNodeConfig nodeCfg : cfg.getServers()) {
                nodes.add(new UpstreamNode(nodeCfg.getHost(), nodeCfg.getPort(), nodeCfg.getWeight()));
            }
            nodesMap.put(name, nodes);

            LoadBalancer balancer = createBalancer(cfg.getStrategy(), nodes);
            balancers.put(name, balancer);

            long interval = cfg.getHealthCheckInterval() > 0 ? cfg.getHealthCheckInterval() : 5000;
            healthChecker.schedule(nodes, interval);

            log.info("Upstream '{}' initialized with {} nodes, strategy={}", name, nodes.size(), cfg.getStrategy());
        });
    }

    /**
     * Select a healthy node for the given upstream name.
     *
     * @param upstreamName name defined in config
     * @param clientIp     client IP (used by ip_hash strategy)
     * @return selected node, or null if none available
     */
    public UpstreamNode select(String upstreamName, String clientIp) {
        LoadBalancer balancer = balancers.get(upstreamName);
        if (balancer == null) {
            log.error("Unknown upstream: {}", upstreamName);
            return null;
        }
        return balancer.select(clientIp);
    }

    public void shutdown() {
        healthChecker.shutdown();
    }

    private LoadBalancer createBalancer(String strategy, List<UpstreamNode> nodes) {
        if (strategy == null) strategy = "round_robin";
        switch (strategy.toLowerCase()) {
            case "least_conn":  return new LeastConnBalancer(nodes);
            case "ip_hash":     return new IpHashBalancer(nodes);
            default:            return new RoundRobinBalancer(nodes);
        }
    }
}
