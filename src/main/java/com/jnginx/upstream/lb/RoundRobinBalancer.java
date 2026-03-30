package com.jnginx.upstream.lb;

import com.jnginx.upstream.UpstreamNode;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Weighted round-robin: expands each node into the pool proportional to its weight.
 * Uses an AtomicInteger counter to maintain position across threads.
 */
public class RoundRobinBalancer implements LoadBalancer {
    private final List<UpstreamNode> pool;
    private final AtomicInteger counter = new AtomicInteger(0);

    public RoundRobinBalancer(List<UpstreamNode> nodes) {
        this.pool = new ArrayList<>();
        // Expand each node by weight
        for (UpstreamNode node : nodes) {
            for (int i = 0; i < node.getWeight(); i++) {
                pool.add(node);
            }
        }
    }

    @Override
    public UpstreamNode select(String clientIp) {
        if (pool.isEmpty()) return null;

        int size = pool.size();
        // Try each slot in the expanded pool at most once
        for (int attempt = 0; attempt < size; attempt++) {
            int idx = Math.abs(counter.getAndIncrement() % size);
            UpstreamNode node = pool.get(idx);
            if (node.isHealthy()) {
                return node;
            }
        }
        return null; // all nodes unhealthy
    }
}
