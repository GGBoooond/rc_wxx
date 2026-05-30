package com.rcwxx.notification.api;

import com.rcwxx.notification.domain.DeliveryAttempt;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.ManualResolution;
import com.rcwxx.notification.domain.NotificationRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JsonCodec {
    public static final int DEFAULT_MAX_ATTEMPTS = 10;
    private static final int DEFAULT_RETRY_DELAY_SECONDS = 30;
    private static final Duration DEFAULT_RETRY_WINDOW = Duration.ofHours(24);

    public NotificationRequest parseSubmitRequest(String json, String id, Instant now) {
        Map<String, Object> object = new Parser(json).parseObject();
        int maxAttempts = intValue(object.get("maxAttempts"), DEFAULT_MAX_ATTEMPTS);
        Instant retryDeadlineAt = instantValue(object.get("retryDeadlineAt"));
        if (retryDeadlineAt == null) {
            retryDeadlineAt = now.plus(DEFAULT_RETRY_WINDOW);
        }
        return new NotificationRequest(
                id,
                stringValue(object.get("supplierId")),
                stringValue(object.get("businessReferenceId")),
                stringValue(object.get("targetUrl")),
                stringValue(object.get("method")),
                stringMap(object.get("headers")),
                stringValue(object.get("body")),
                DeliveryStatus.ACCEPTED,
                now,
                now,
                now,
                null,
                0,
                maxAttempts,
                retryDeadlineAt,
                intValue(object.get("retryDelaySeconds"), DEFAULT_RETRY_DELAY_SECONDS),
                null);
    }

    public String parseManualReason(String json) {
        Map<String, Object> object = new Parser(json).parseObject();
        String reason = stringValue(object.get("reason"));
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("reason is required");
        }
        return reason.trim();
    }

    public String submitResponse(NotificationRequest notification, boolean duplicate) {
        return "{"
                + "\"id\":" + quote(notification.id()) + ","
                + "\"status\":" + quote(notification.status().name()) + ","
                + "\"duplicate\":" + duplicate
                + "}";
    }

    public String errorResponse(String message) {
        return "{\"message\":" + quote(message) + "}";
    }

    public String notificationList(List<NotificationRequest> notifications) {
        StringBuilder builder = new StringBuilder();
        builder.append("{\"items\":[");
        for (int i = 0; i < notifications.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(notificationStatus(notifications.get(i)));
        }
        builder.append("]}");
        return builder.toString();
    }

    public String notificationStatus(NotificationRequest notification) {
        StringBuilder builder = new StringBuilder();
        builder.append('{');
        field(builder, "id", notification.id());
        field(builder, "supplierId", notification.supplierId());
        field(builder, "businessReferenceId", notification.businessReferenceId());
        field(builder, "status", notification.status().name());
        numberField(builder, "attemptCount", notification.attemptCount());
        numberField(builder, "maxAttempts", notification.maxAttempts());
        instantField(builder, "lastAttemptAt", notification.lastAttemptAt());
        instantField(builder, "nextAttemptAt", notification.nextAttemptAt());
        instantField(builder, "retryDeadlineAt", notification.retryDeadlineAt());
        nullableField(builder, "latestFailureReason", notification.latestFailureReason());
        instantField(builder, "createdAt", notification.createdAt());
        instantField(builder, "updatedAt", notification.updatedAt());
        trimTrailingComma(builder);
        builder.append('}');
        return builder.toString();
    }

    public String notificationLine(NotificationRequest notification) {
        StringBuilder builder = new StringBuilder();
        builder.append('{');
        field(builder, "id", notification.id());
        field(builder, "supplierId", notification.supplierId());
        field(builder, "businessReferenceId", notification.businessReferenceId());
        field(builder, "targetUrl", notification.targetUrl());
        field(builder, "method", notification.method());
        headersField(builder, notification.headers());
        field(builder, "body", notification.body());
        field(builder, "status", notification.status().name());
        instantField(builder, "createdAt", notification.createdAt());
        instantField(builder, "updatedAt", notification.updatedAt());
        instantField(builder, "nextAttemptAt", notification.nextAttemptAt());
        instantField(builder, "lastAttemptAt", notification.lastAttemptAt());
        numberField(builder, "attemptCount", notification.attemptCount());
        numberField(builder, "maxAttempts", notification.maxAttempts());
        instantField(builder, "retryDeadlineAt", notification.retryDeadlineAt());
        numberField(builder, "retryDelaySeconds", notification.retryDelaySeconds());
        nullableField(builder, "latestFailureReason", notification.latestFailureReason());
        trimTrailingComma(builder);
        builder.append('}');
        return builder.toString();
    }

    public NotificationRequest parseNotificationLine(String json) {
        Map<String, Object> object = new Parser(json).parseObject();
        Instant createdAt = instantValue(object.get("createdAt"));
        Instant retryDeadlineAt = instantValue(object.get("retryDeadlineAt"));
        if (retryDeadlineAt == null && createdAt != null) {
            retryDeadlineAt = createdAt.plus(DEFAULT_RETRY_WINDOW);
        }
        return new NotificationRequest(
                stringValue(object.get("id")),
                stringValue(object.get("supplierId")),
                stringValue(object.get("businessReferenceId")),
                stringValue(object.get("targetUrl")),
                stringValue(object.get("method")),
                stringMap(object.get("headers")),
                stringValue(object.get("body")),
                DeliveryStatus.valueOf(stringValue(object.get("status"))),
                createdAt,
                instantValue(object.get("updatedAt")),
                instantValue(object.get("nextAttemptAt")),
                instantValue(object.get("lastAttemptAt")),
                intValue(object.get("attemptCount"), 0),
                intValue(object.get("maxAttempts"), DEFAULT_MAX_ATTEMPTS),
                retryDeadlineAt,
                intValue(object.get("retryDelaySeconds"), DEFAULT_RETRY_DELAY_SECONDS),
                stringValue(object.get("latestFailureReason")));
    }

    public String manualResolutionLine(ManualResolution resolution) {
        StringBuilder builder = new StringBuilder();
        builder.append('{');
        field(builder, "id", resolution.id());
        field(builder, "notificationId", resolution.notificationId());
        field(builder, "operator", resolution.operator());
        field(builder, "action", resolution.action());
        field(builder, "reason", resolution.reason());
        instantField(builder, "createdAt", resolution.createdAt());
        trimTrailingComma(builder);
        builder.append('}');
        return builder.toString();
    }

    public ManualResolution parseManualResolutionLine(String json) {
        Map<String, Object> object = new Parser(json).parseObject();
        return new ManualResolution(
                stringValue(object.get("id")),
                stringValue(object.get("notificationId")),
                stringValue(object.get("operator")),
                stringValue(object.get("action")),
                stringValue(object.get("reason")),
                instantValue(object.get("createdAt")));
    }

    public String attemptLine(DeliveryAttempt attempt) {
        StringBuilder builder = new StringBuilder();
        builder.append('{');
        field(builder, "id", attempt.id());
        field(builder, "notificationId", attempt.notificationId());
        numberField(builder, "attemptNumber", attempt.attemptNumber());
        instantField(builder, "startedAt", attempt.startedAt());
        instantField(builder, "finishedAt", attempt.finishedAt());
        field(builder, "outcome", attempt.outcome());
        if (attempt.responseStatus() == null) {
            nullField(builder, "responseStatus");
        } else {
            numberField(builder, "responseStatus", attempt.responseStatus());
        }
        nullableField(builder, "failureReason", attempt.failureReason());
        trimTrailingComma(builder);
        builder.append('}');
        return builder.toString();
    }

    public DeliveryAttempt parseAttemptLine(String json) {
        Map<String, Object> object = new Parser(json).parseObject();
        return new DeliveryAttempt(
                stringValue(object.get("id")),
                stringValue(object.get("notificationId")),
                intValue(object.get("attemptNumber"), 0),
                instantValue(object.get("startedAt")),
                instantValue(object.get("finishedAt")),
                stringValue(object.get("outcome")),
                nullableInt(object.get("responseStatus")),
                stringValue(object.get("failureReason")));
    }

    private static void field(StringBuilder builder, String name, String value) {
        builder.append(quote(name)).append(':').append(quote(value)).append(',');
    }

    private static void nullableField(StringBuilder builder, String name, String value) {
        if (value == null) {
            nullField(builder, name);
        } else {
            field(builder, name, value);
        }
    }

    private static void numberField(StringBuilder builder, String name, int value) {
        builder.append(quote(name)).append(':').append(value).append(',');
    }

    private static void instantField(StringBuilder builder, String name, Instant value) {
        if (value == null) {
            nullField(builder, name);
        } else {
            field(builder, name, value.toString());
        }
    }

    private static void nullField(StringBuilder builder, String name) {
        builder.append(quote(name)).append(":null,");
    }

    private static void headersField(StringBuilder builder, Map<String, String> headers) {
        builder.append(quote("headers")).append(":{");
        int index = 0;
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (index++ > 0) {
                builder.append(',');
            }
            builder.append(quote(entry.getKey())).append(':').append(quote(entry.getValue()));
        }
        builder.append("},");
    }

    private static void trimTrailingComma(StringBuilder builder) {
        if (builder.length() > 0 && builder.charAt(builder.length() - 1) == ',') {
            builder.deleteCharAt(builder.length() - 1);
        }
    }

    private static String quote(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + escape(value) + "\"";
    }

    private static String escape(String value) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\\':
                    builder.append("\\\\");
                    break;
                case '"':
                    builder.append("\\\"");
                    break;
                case '\n':
                    builder.append("\\n");
                    break;
                case '\r':
                    builder.append("\\r");
                    break;
                case '\t':
                    builder.append("\\t");
                    break;
                default:
                    builder.append(ch);
            }
        }
        return builder.toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> stringMap(Object value) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!(value instanceof Map<?, ?>)) {
            return result;
        }
        Map<?, ?> raw = (Map<?, ?>) value;
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            result.put(String.valueOf(entry.getKey()), stringValue(entry.getValue()));
        }
        return result;
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static int intValue(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number) {
            Number number = (Number) value;
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private static Integer nullableInt(Object value) {
        return value == null ? null : intValue(value, 0);
    }

    private static Instant instantValue(Object value) {
        String text = stringValue(value);
        return text == null || text.trim().isEmpty() ? null : Instant.parse(text);
    }

    private static class Parser {
        private final String json;
        private int index;

        Parser(String json) {
            this.json = json == null ? "" : json;
        }

        Map<String, Object> parseObject() {
            Object value = parseValue();
            if (!(value instanceof Map<?, ?>)) {
                throw new IllegalArgumentException("JSON object expected");
            }
            Map<?, ?> map = (Map<?, ?>) value;
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            skipWhitespace();
            if (index != json.length()) {
                throw new IllegalArgumentException("Unexpected JSON content");
            }
            return result;
        }

        private Object parseValue() {
            skipWhitespace();
            if (index >= json.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char ch = json.charAt(index);
            if (ch == '"') {
                return parseString();
            }
            if (ch == '{') {
                return parseMap();
            }
            if (ch == '[') {
                return parseArray();
            }
            if (json.startsWith("true", index)) {
                index += 4;
                return Boolean.TRUE;
            }
            if (json.startsWith("false", index)) {
                index += 5;
                return Boolean.FALSE;
            }
            if (json.startsWith("null", index)) {
                index += 4;
                return null;
            }
            return parseNumber();
        }

        private Map<String, Object> parseMap() {
            expect('{');
            Map<String, Object> result = new LinkedHashMap<>();
            skipWhitespace();
            if (peek('}')) {
                index++;
                return result;
            }
            while (true) {
                String key = parseString();
                skipWhitespace();
                expect(':');
                result.put(key, parseValue());
                skipWhitespace();
                if (peek('}')) {
                    index++;
                    return result;
                }
                expect(',');
            }
        }

        private List<Object> parseArray() {
            expect('[');
            List<Object> result = new ArrayList<>();
            skipWhitespace();
            if (peek(']')) {
                index++;
                return result;
            }
            while (true) {
                result.add(parseValue());
                skipWhitespace();
                if (peek(']')) {
                    index++;
                    return result;
                }
                expect(',');
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder builder = new StringBuilder();
            while (index < json.length()) {
                char ch = json.charAt(index++);
                if (ch == '"') {
                    return builder.toString();
                }
                if (ch == '\\') {
                    if (index >= json.length()) {
                        throw new IllegalArgumentException("Invalid JSON escape");
                    }
                    char escaped = json.charAt(index++);
                    switch (escaped) {
                        case '"':
                            builder.append('"');
                            break;
                        case '\\':
                            builder.append('\\');
                            break;
                        case '/':
                            builder.append('/');
                            break;
                        case 'b':
                            builder.append('\b');
                            break;
                        case 'f':
                            builder.append('\f');
                            break;
                        case 'n':
                            builder.append('\n');
                            break;
                        case 'r':
                            builder.append('\r');
                            break;
                        case 't':
                            builder.append('\t');
                            break;
                        case 'u':
                            if (index + 4 > json.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape");
                            }
                            String hex = json.substring(index, index + 4);
                            builder.append((char) Integer.parseInt(hex, 16));
                            index += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("Unsupported JSON escape: " + escaped);
                    }
                } else {
                    builder.append(ch);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Number parseNumber() {
            int start = index;
            if (peek('-')) {
                index++;
            }
            while (index < json.length() && Character.isDigit(json.charAt(index))) {
                index++;
            }
            if (index < json.length() && json.charAt(index) == '.') {
                index++;
                while (index < json.length() && Character.isDigit(json.charAt(index))) {
                    index++;
                }
                return Double.parseDouble(json.substring(start, index));
            }
            if (start == index) {
                throw new IllegalArgumentException("JSON value expected");
            }
            return Long.parseLong(json.substring(start, index));
        }

        private void expect(char expected) {
            skipWhitespace();
            if (index >= json.length() || json.charAt(index) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "'");
            }
            index++;
        }

        private boolean peek(char expected) {
            return index < json.length() && json.charAt(index) == expected;
        }

        private void skipWhitespace() {
            while (index < json.length() && Character.isWhitespace(json.charAt(index))) {
                index++;
            }
        }
    }
}
