package com.jnginx.config;

public class SslConfig {
    private boolean enabled = false;
    private String cert;
    private String key;
    private String password;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getCert() { return cert; }
    public void setCert(String cert) { this.cert = cert; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
