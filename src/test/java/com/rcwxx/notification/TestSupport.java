package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

final class TestSupport {
    private TestSupport() {
    }

    static Path tempDir(String name) throws IOException {
        return Files.createTempDirectory("rc-wxx-" + name + "-");
    }

    static NotificationService service(FileNotificationStore store) {
        return new NotificationService(store, new JsonCodec(), Clock.fixed(Instant.parse("2026-05-29T08:00:00Z"), ZoneOffset.UTC));
    }

    static String submitJson(String targetUrl) {
        return "{"
                + "\"supplierId\":\"crm\","
                + "\"businessReferenceId\":\"subscription-1\","
                + "\"targetUrl\":\"" + targetUrl + "\","
                + "\"method\":\"POST\","
                + "\"headers\":{\"Content-Type\":\"application/json\"},"
                + "\"body\":\"{\\\"ok\\\":true}\","
                + "\"maxAttempts\":3,"
                + "\"retryDelaySeconds\":1"
                + "}";
    }

    static String submitJsonWithDefaults(String targetUrl) {
        return "{"
                + "\"supplierId\":\"crm\","
                + "\"businessReferenceId\":\"subscription-1\","
                + "\"targetUrl\":\"" + targetUrl + "\","
                + "\"method\":\"POST\","
                + "\"headers\":{\"Content-Type\":\"application/json\"},"
                + "\"body\":\"{\\\"ok\\\":true}\","
                + "\"retryDelaySeconds\":1"
                + "}";
    }

    static HttpResult requestWithHeaders(String method, String url, String body, String... headers) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);
        for (int i = 0; i + 1 < headers.length; i += 2) {
            connection.setRequestProperty(headers[i], headers[i + 1]);
        }
        if (body != null) {
            connection.setDoOutput(true);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setFixedLengthStreamingMode(bytes.length);
            connection.getOutputStream().write(bytes);
        }
        int status = connection.getResponseCode();
        byte[] response = readAll(status >= 400 ? connection.getErrorStream() : connection.getInputStream());
        return new HttpResult(status, new String(response, StandardCharsets.UTF_8));
    }

    static HttpResult request(String method, String url, String body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);
        if (body != null) {
            connection.setDoOutput(true);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setFixedLengthStreamingMode(bytes.length);
            connection.getOutputStream().write(bytes);
        }
        int status = connection.getResponseCode();
        byte[] response = readAll(status >= 400 ? connection.getErrorStream() : connection.getInputStream());
        return new HttpResult(status, new String(response, StandardCharsets.UTF_8));
    }

    private static byte[] readAll(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return new byte[0];
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    static final class HttpResult {
        final int status;
        final String body;

        HttpResult(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }
}
