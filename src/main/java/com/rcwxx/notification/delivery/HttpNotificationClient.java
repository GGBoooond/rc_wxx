package com.rcwxx.notification.delivery;

import com.rcwxx.notification.domain.NotificationRequest;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

public class HttpNotificationClient {
    private final Duration timeout;

    public HttpNotificationClient() {
        this(Duration.ofSeconds(10));
    }

    public HttpNotificationClient(Duration timeout) {
        this.timeout = timeout;
    }

    public DeliveryResult send(NotificationRequest notification) {
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(notification.targetUrl()).toURL().openConnection();
            connection.setRequestMethod(notification.method().toUpperCase());
            connection.setConnectTimeout((int) timeout.toMillis());
            connection.setReadTimeout((int) timeout.toMillis());
            connection.setDoOutput(true);
            for (Map.Entry<String, String> header : notification.headers().entrySet()) {
                connection.setRequestProperty(header.getKey(), header.getValue());
            }
            byte[] body = notification.body().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream outputStream = connection.getOutputStream()) {
                outputStream.write(body);
            }

            int statusCode = connection.getResponseCode();
            if (statusCode >= 200 && statusCode < 300) {
                return DeliveryResult.success(statusCode);
            }
            return DeliveryResult.failure(statusCode, "HTTP status " + statusCode);
        } catch (Exception exception) {
            return DeliveryResult.failure(null, exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }

    public static class DeliveryResult {
        private final boolean success;
        private final Integer responseStatus;
        private final String failureReason;

        private DeliveryResult(boolean success, Integer responseStatus, String failureReason) {
            this.success = success;
            this.responseStatus = responseStatus;
            this.failureReason = failureReason;
        }

        public static DeliveryResult failure(Integer responseStatus, String failureReason) {
            return new DeliveryResult(false, responseStatus, failureReason);
        }

        public static DeliveryResult success(Integer responseStatus) {
            return new DeliveryResult(true, responseStatus, null);
        }

        public boolean success() {
            return success;
        }

        public Integer responseStatus() {
            return responseStatus;
        }

        public String failureReason() {
            return failureReason;
        }
    }
}
