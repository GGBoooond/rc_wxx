package com.rcwxx.notification.api;

import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.NotificationService.ForbiddenOperatorException;
import com.rcwxx.notification.service.NotificationService.InvalidNotificationException;
import com.rcwxx.notification.service.NotificationService.InvalidStateException;
import com.rcwxx.notification.service.NotificationService.NotificationNotFoundException;
import com.rcwxx.notification.service.NotificationService.SubmissionResult;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NotificationHttpServer {
    private final HttpServer server;
    private final NotificationService service;
    private final JsonCodec jsonCodec;
    private final ExecutorService executor;

    public NotificationHttpServer(int port, NotificationService service, JsonCodec jsonCodec) throws IOException {
        this(HttpServer.create(new InetSocketAddress(port), 0), service, jsonCodec);
    }

    public NotificationHttpServer(HttpServer server, NotificationService service, JsonCodec jsonCodec) {
        this.server = server;
        this.service = service;
        this.jsonCodec = jsonCodec;
        this.server.createContext("/notifications", this::handleNotifications);
        this.executor = Executors.newFixedThreadPool(4);
        this.server.setExecutor(executor);
    }

    public void start() {
        server.start();
    }

    public void stop(int delaySeconds) {
        server.stop(delaySeconds);
        executor.shutdownNow();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void handleNotifications(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            if ("POST".equals(method) && "/notifications".equals(path)) {
                handleSubmit(exchange);
                return;
            }
            if ("GET".equals(method) && "/notifications".equals(path)) {
                handleList(exchange);
                return;
            }
            if (path.startsWith("/notifications/")) {
                String remainder = path.substring("/notifications/".length());
                if ("GET".equals(method) && !remainder.contains("/")) {
                    handleGet(exchange, remainder);
                    return;
                }
                if ("POST".equals(method) && remainder.endsWith("/manual-retry")) {
                    String id = remainder.substring(0, remainder.length() - "/manual-retry".length());
                    handleManualRetry(exchange, id);
                    return;
                }
                if ("POST".equals(method) && remainder.endsWith("/mark-handled")) {
                    String id = remainder.substring(0, remainder.length() - "/mark-handled".length());
                    handleMarkHandled(exchange, id);
                    return;
                }
            }
            send(exchange, 404, jsonCodec.errorResponse("route not found"));
        } catch (InvalidNotificationException exception) {
            send(exchange, 400, jsonCodec.errorResponse(exception.getMessage()));
        } catch (ForbiddenOperatorException exception) {
            send(exchange, 403, jsonCodec.errorResponse(exception.getMessage()));
        } catch (NotificationNotFoundException exception) {
            send(exchange, 404, jsonCodec.errorResponse(exception.getMessage()));
        } catch (InvalidStateException exception) {
            send(exchange, 409, jsonCodec.errorResponse(exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            send(exchange, 400, jsonCodec.errorResponse(exception.getMessage()));
        } catch (Exception exception) {
            send(exchange, 500, jsonCodec.errorResponse("internal server error"));
        }
    }

    private void handleSubmit(HttpExchange exchange) throws IOException {
        String body = readBody(exchange.getRequestBody());
        SubmissionResult result = service.submitJson(body);
        send(exchange, result.duplicate() ? 409 : 202, jsonCodec.submitResponse(result.notification(), result.duplicate()));
    }

    private void handleGet(HttpExchange exchange, String rawId) throws IOException {
        String id = URLDecoder.decode(rawId, StandardCharsets.UTF_8.name());
        Optional<NotificationRequest> notification = service.findById(id);
        if (!notification.isPresent()) {
            send(exchange, 404, jsonCodec.errorResponse("notification not found"));
            return;
        }
        send(exchange, 200, jsonCodec.notificationStatus(notification.get()));
    }

    private void handleList(HttpExchange exchange) throws IOException {
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        DeliveryStatus status = null;
        if (query.containsKey("status") && !isBlank(query.get("status"))) {
            status = DeliveryStatus.valueOf(query.get("status"));
        }
        Instant createdFrom = parseInstant(query.get("createdFrom"));
        Instant createdTo = parseInstant(query.get("createdTo"));
        send(exchange, 200, jsonCodec.notificationList(service.list(
                status,
                query.get("supplierId"),
                query.get("businessReferenceId"),
                createdFrom,
                createdTo)));
    }

    private void handleManualRetry(HttpExchange exchange, String rawId) throws IOException {
        String id = URLDecoder.decode(rawId, StandardCharsets.UTF_8.name());
        String body = readBody(exchange.getRequestBody());
        String reason = jsonCodec.parseManualReason(body);
        NotificationRequest notification = service.manualRetry(
                id,
                exchange.getRequestHeaders().getFirst("X-Operator-Role"),
                exchange.getRequestHeaders().getFirst("X-Operator-Id"),
                reason);
        send(exchange, 200, jsonCodec.notificationStatus(notification));
    }

    private void handleMarkHandled(HttpExchange exchange, String rawId) throws IOException {
        String id = URLDecoder.decode(rawId, StandardCharsets.UTF_8.name());
        String body = readBody(exchange.getRequestBody());
        String reason = jsonCodec.parseManualReason(body);
        NotificationRequest notification = service.markHandled(
                id,
                exchange.getRequestHeaders().getFirst("X-Operator-Role"),
                exchange.getRequestHeaders().getFirst("X-Operator-Id"),
                reason);
        send(exchange, 200, jsonCodec.notificationStatus(notification));
    }

    private String readBody(InputStream inputStream) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new LinkedHashMap<>();
        if (isBlank(rawQuery)) {
            return result;
        }
        for (String part : rawQuery.split("&")) {
            String[] pair = part.split("=", 2);
            String key = decode(pair[0]);
            String value = pair.length > 1 ? decode(pair[1]) : "";
            result.put(key, value);
        }
        return result;
    }

    private Instant parseInstant(String value) {
        if (isBlank(value)) {
            return null;
        }
        return Instant.parse(value);
    }

    private String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception exception) {
            throw new IllegalArgumentException("invalid URL encoding");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void send(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(bytes);
        }
    }
}
