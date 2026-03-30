package com.jnginx.upstream.lb;

import com.jnginx.upstream.UpstreamNode;

import java.util.List;

/**
 * Selects the healthy node with the fewest active connections.
 */
public class LeastConnBalancer implements LoadBalancer {
    private final List<UpstreamNode> nodes;

    public LeastConnBalancer(List<UpstreamNode> nodes) {
        this.nodes = nodes;
    }

    @Override
    public UpstreamNode select(String clientIp) {
        UpstreamNode best = null;
        int bestScore = Integer.MAX_VALUE;

        for (UpstreamNode node : nodes) {
            if (!node.isHealthy()) continue;
            // Weight-adjusted: score = activeConnections / weight
            int score = node.getActiveConnections() / node.getWeight();
            if (score < bestScore) {
                bestScore = score;
                best = node;
            }
        }
        return best;
    }
}
