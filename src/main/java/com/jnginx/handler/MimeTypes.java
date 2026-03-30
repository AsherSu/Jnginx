package com.jnginx.handler;

import java.util.HashMap;
import java.util.Map;

public final class MimeTypes {
    private static final Map<String, String> TYPES = new HashMap<>();

    static {
        TYPES.put("html", "text/html; charset=UTF-8");
        TYPES.put("htm",  "text/html; charset=UTF-8");
        TYPES.put("css",  "text/css; charset=UTF-8");
        TYPES.put("js",   "application/javascript; charset=UTF-8");
        TYPES.put("json", "application/json; charset=UTF-8");
        TYPES.put("xml",  "application/xml; charset=UTF-8");
        TYPES.put("txt",  "text/plain; charset=UTF-8");
        TYPES.put("png",  "image/png");
        TYPES.put("jpg",  "image/jpeg");
        TYPES.put("jpeg", "image/jpeg");
        TYPES.put("gif",  "image/gif");
        TYPES.put("svg",  "image/svg+xml");
        TYPES.put("ico",  "image/x-icon");
        TYPES.put("webp", "image/webp");
        TYPES.put("pdf",  "application/pdf");
        TYPES.put("zip",  "application/zip");
        TYPES.put("gz",   "application/gzip");
        TYPES.put("mp4",  "video/mp4");
        TYPES.put("mp3",  "audio/mpeg");
        TYPES.put("woff", "font/woff");
        TYPES.put("woff2","font/woff2");
        TYPES.put("ttf",  "font/ttf");
        TYPES.put("otf",  "font/otf");
    }

    private MimeTypes() {}

    public static String forFile(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot >= 0) {
            String ext = filename.substring(dot + 1).toLowerCase();
            return TYPES.getOrDefault(ext, "application/octet-stream");
        }
        return "application/octet-stream";
    }

    public static boolean isCompressible(String mimeType) {
        if (mimeType == null) return false;
        return mimeType.startsWith("text/")
                || mimeType.contains("javascript")
                || mimeType.contains("json")
                || mimeType.contains("xml")
                || mimeType.contains("svg");
    }
}
