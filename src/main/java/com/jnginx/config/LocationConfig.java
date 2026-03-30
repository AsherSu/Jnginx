package com.jnginx.config;

import java.util.HashMap;
import java.util.Map;

public class LocationConfig {
    private String path;
    private boolean regex = false;

    // Static file serving
    private String root;
    private String index = "index.html";
    private boolean gzip = false;

    // Reverse proxy
    private String proxyPass;
    private Map<String, String> proxySetHeader = new HashMap<>();

    // Rate limiting: max requests per second per IP (0 = disabled)
    private int rateLimit = 0;

    // Return directive (redirect / fixed response)
    private int returnCode = 0;
    private String returnBody;

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }

    public boolean isRegex() { return regex; }
    public void setRegex(boolean regex) { this.regex = regex; }

    public String getRoot() { return root; }
    public void setRoot(String root) { this.root = root; }

    public String getIndex() { return index; }
    public void setIndex(String index) { this.index = index; }

    public boolean isGzip() { return gzip; }
    public void setGzip(boolean gzip) { this.gzip = gzip; }

    public String getProxyPass() { return proxyPass; }
    public void setProxyPass(String proxyPass) { this.proxyPass = proxyPass; }

    public Map<String, String> getProxySetHeader() { return proxySetHeader; }
    public void setProxySetHeader(Map<String, String> proxySetHeader) {
        this.proxySetHeader = proxySetHeader;
    }

    public int getRateLimit() { return rateLimit; }
    public void setRateLimit(int rateLimit) { this.rateLimit = rateLimit; }

    public int getReturnCode() { return returnCode; }
    public void setReturnCode(int returnCode) { this.returnCode = returnCode; }

    public String getReturnBody() { return returnBody; }
    public void setReturnBody(String returnBody) { this.returnBody = returnBody; }
}
