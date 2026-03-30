package com.jnginx.handler;

import com.jnginx.config.LocationConfig;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import io.netty.handler.stream.ChunkedFile;
import io.netty.buffer.Unpooled;
import io.netty.util.CharsetUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class StaticFileHandler {
    private static final Logger log = LoggerFactory.getLogger(StaticFileHandler.class);

    private static final String HTTP_DATE_FORMAT = "EEE, dd MMM yyyy HH:mm:ss zzz";
    private static final long CACHE_SECONDS = 86400;

    private StaticFileHandler() {}

    public static void serve(ChannelHandlerContext ctx, FullHttpRequest request, LocationConfig location) {
        String uri = sanitizeUri(request.uri(), location);
        if (uri == null) {
            RequestDispatcher.sendError(ctx, HttpResponseStatus.FORBIDDEN, "Forbidden");
            request.release();
            return;
        }

        File file = new File(uri);
        if (file.isDirectory()) {
            file = new File(file, location.getIndex());
        }

        if (!file.exists() || !file.isFile()) {
            RequestDispatcher.sendError(ctx, HttpResponseStatus.NOT_FOUND, "File not found: " + request.uri());
            request.release();
            return;
        }

        if (!file.canRead()) {
            RequestDispatcher.sendError(ctx, HttpResponseStatus.FORBIDDEN, "Access denied");
            request.release();
            return;
        }

        // Capture as effectively-final reference for use in lambdas
        final File resolvedFile = file;

        // ETag check (based on file last-modified + length)
        String etag = "\"" + resolvedFile.lastModified() + "-" + resolvedFile.length() + "\"";
        String ifNoneMatch = request.headers().get(HttpHeaderNames.IF_NONE_MATCH);
        if (etag.equals(ifNoneMatch)) {
            DefaultFullHttpResponse notModified = new DefaultFullHttpResponse(
                    HttpVersion.HTTP_1_1, HttpResponseStatus.NOT_MODIFIED);
            setCommonHeaders(notModified, etag, resolvedFile);
            ctx.writeAndFlush(notModified);
            request.release();
            return;
        }

        String mimeType = MimeTypes.forFile(resolvedFile.getName());
        long fileLength = resolvedFile.length();

        // Range request support
        String rangeHeader = request.headers().get(HttpHeaderNames.RANGE);
        long[] range = parseRange(rangeHeader, fileLength);
        boolean isRange = range != null;
        long start = isRange ? range[0] : 0;
        long end = isRange ? range[1] : fileLength - 1;
        long contentLength = end - start + 1;

        HttpResponseStatus status = isRange ? HttpResponseStatus.PARTIAL_CONTENT : HttpResponseStatus.OK;
        DefaultHttpResponse response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, status);
        setCommonHeaders(response, etag, resolvedFile);
        response.headers()
                .set(HttpHeaderNames.CONTENT_TYPE, mimeType)
                .set(HttpHeaderNames.CONTENT_LENGTH, contentLength)
                .set(HttpHeaderNames.ACCEPT_RANGES, "bytes");

        if (isRange) {
            response.headers().set(HttpHeaderNames.CONTENT_RANGE,
                    "bytes " + start + "-" + end + "/" + fileLength);
        }

        // Write response header
        ctx.write(response);

        // Send file content using zero-copy ChunkedFile
        try {
            RandomAccessFile raf = new RandomAccessFile(resolvedFile, "r");
            ChannelFuture lastWrite = ctx.writeAndFlush(new ChunkedFile(raf, start, contentLength, 8192));
            lastWrite.addListener(f -> {
                try { raf.close(); } catch (Exception ignored) {}
                if (!f.isSuccess()) {
                    log.warn("Error sending file {}: {}", resolvedFile.getName(), f.cause().getMessage());
                    ctx.close();
                }
            });
        } catch (FileNotFoundException e) {
            RequestDispatcher.sendError(ctx, HttpResponseStatus.NOT_FOUND, "File not found");
        } catch (Exception e) {
            log.error("Error serving file {}: {}", resolvedFile.getAbsolutePath(), e.getMessage(), e);
            RequestDispatcher.sendError(ctx, HttpResponseStatus.INTERNAL_SERVER_ERROR, "IO error");
        } finally {
            request.release();
        }
    }

    private static String sanitizeUri(String rawUri, LocationConfig location) {
        // Strip query string
        int q = rawUri.indexOf('?');
        String path = q >= 0 ? rawUri.substring(0, q) : rawUri;

        // Decode percent encoding
        try {
            path = java.net.URLDecoder.decode(path, "UTF-8");
        } catch (Exception e) {
            return null;
        }

        // Prevent path traversal
        if (path.contains("..") || path.contains("//")) {
            return null;
        }

        String root = location.getRoot();
        if (!root.endsWith(File.separator)) {
            root = root + File.separator;
        }

        // Strip the location prefix from the URI to form file path
        String locationPath = location.getPath();
        String relative = path.startsWith(locationPath)
                ? path.substring(locationPath.length())
                : path;

        // Normalize to OS separator
        String filePath = root + relative.replace("/", File.separator);
        return filePath;
    }

    private static void setCommonHeaders(HttpResponse response, String etag, File file) {
        SimpleDateFormat fmt = new SimpleDateFormat(HTTP_DATE_FORMAT, Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("GMT"));

        response.headers()
                .set(HttpHeaderNames.ETAG, etag)
                .set(HttpHeaderNames.LAST_MODIFIED, fmt.format(new Date(file.lastModified())))
                .set(HttpHeaderNames.CACHE_CONTROL, "max-age=" + CACHE_SECONDS)
                .set(HttpHeaderNames.DATE, fmt.format(new Date()))
                .set(HttpHeaderNames.SERVER, "Jnginx");
    }

    /**
     * Parse Range: bytes=start-end header.
     * Returns [start, end] or null if no valid range header.
     */
    private static long[] parseRange(String rangeHeader, long fileLength) {
        if (rangeHeader == null || !rangeHeader.startsWith("bytes=")) return null;
        try {
            String spec = rangeHeader.substring(6);
            String[] parts = spec.split("-");
            if (parts.length != 2) return null;
            long start = parts[0].isEmpty() ? fileLength - Long.parseLong(parts[1])
                                            : Long.parseLong(parts[0]);
            long end   = parts[1].isEmpty() ? fileLength - 1 : Long.parseLong(parts[1]);
            if (start < 0 || end >= fileLength || start > end) return null;
            return new long[]{start, end};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
