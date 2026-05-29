package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.domain.NotificationRequest;

import java.time.Instant;

public class JsonCodecTest {
    public static void main(String[] args) {
        JsonCodec codec = new JsonCodec();
        NotificationRequest request = codec.parseSubmitRequest(
                TestSupport.submitJson("http://localhost:8081/notify"),
                "n-1",
                Instant.parse("2026-05-29T08:00:00Z"));

        assert request.supplierId().equals("crm");
        assert request.headers().get("Content-Type").equals("application/json");
        assert request.body().equals("{\"ok\":true}");

        String line = codec.notificationLine(request);
        NotificationRequest parsed = codec.parseNotificationLine(line);
        assert parsed.id().equals("n-1");
        assert parsed.body().equals("{\"ok\":true}");
    }
}
