package com.jnginx.config;

import java.util.ArrayList;
import java.util.List;

public class ServerBlockConfig {
    private int listen = 80;
    private String serverName = "_";
    private SslConfig ssl;
    private List<LocationConfig> locations = new ArrayList<>();

    public int getListen() { return listen; }
    public void setListen(int listen) { this.listen = listen; }

    public String getServerName() { return serverName; }
    public void setServerName(String serverName) { this.serverName = serverName; }

    public SslConfig getSsl() { return ssl; }
    public void setSsl(SslConfig ssl) { this.ssl = ssl; }

    public List<LocationConfig> getLocations() { return locations; }
    public void setLocations(List<LocationConfig> locations) { this.locations = locations; }

    public boolean isSslEnabled() {
        return ssl != null && ssl.isEnabled();
    }
}
