package com.jnginx.upstream.lb;

import com.jnginx.upstream.UpstreamNode;

public interface LoadBalancer {
    /**
     * Select a healthy upstream node.
     *
     * @param clientIp the originating client IP (used by ip_hash strategy)
     * @return a healthy node, or null if no healthy nodes are available
     */
    UpstreamNode select(String clientIp);
}
