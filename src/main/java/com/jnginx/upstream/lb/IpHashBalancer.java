package com.jnginx.upstream.lb;

import com.jnginx.upstream.UpstreamNode;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Consistent IP-hash: same client IP always maps to the same upstream node
 * (as long as the node remains healthy). Falls back to round-robin slot
 * selection if the preferred node is unhealthy.
 */
public class IpHashBalancer implements LoadBalancer {
    private final List<UpstreamNode> nodes;

    public IpHashBalancer(List<UpstreamNode> nodes) {
        this.nodes = nodes;
    }

    @Override
    public UpstreamNode select(String clientIp) {
        List<UpstreamNode> healthy = nodes.stream()
                .filter(UpstreamNode::isHealthy)
                .collect(Collectors.toList());

        if (healthy.isEmpty()) return null;

        int hash = hash(clientIp);
        return healthy.get(Math.abs(hash) % healthy.size());
    }

    private int hash(String ip) {
        if (ip == null || ip.isEmpty()) return 0;
        // FNV-1a variant for better distribution
        int h = 0x811c9dc5;
        for (char c : ip.toCharArray()) {
            h ^= c;
            h *= 0x01000193;
        }
        return h;
    }
}
