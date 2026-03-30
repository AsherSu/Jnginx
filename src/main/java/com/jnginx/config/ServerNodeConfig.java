package com.jnginx.config;

public class ServerNodeConfig {
    private String host = "127.0.0.1";
    private int port = 8080;
    private int weight = 1;

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public int getWeight() { return weight; }
    public void setWeight(int weight) { this.weight = weight; }

    @Override
    public String toString() {
        return host + ":" + port;
    }
}
