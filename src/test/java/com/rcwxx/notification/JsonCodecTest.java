package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.ManualResolution;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.time.Instant;

public class JsonCodecTest {
    public static void main(String[] args) throws Exception {
        JsonCodec codec = new JsonCodec();
        Instant now = Instant.parse("2026-05-29T08:00:00Z");
        NotificationRequest request = codec.parseSubmitRequest(
                TestSupport.submitJsonWithDefaults("http://localhost:8081/notify"),
                "n-1",
                now);

        assert request.supplierId().equals("crm");
        assert request.headers().get("Content-Type").equals("application/json");
        assert request.body().equals("{\"ok\":true}");
        assert request.maxAttempts() == JsonCodec.DEFAULT_MAX_ATTEMPTS;
        assert request.retryDeadlineAt().equals(now.plusSeconds(24 * 3600));

        String line = codec.notificationLine(request);
        NotificationRequest parsed = codec.parseNotificationLine(line);
        assert parsed.id().equals("n-1");
        assert parsed.body().equals("{\"ok\":true}");
        assert parsed.retryDeadlineAt().equals(request.retryDeadlineAt());

        NotificationRequest manualHandled = new NotificationRequest(
                "n-2", "crm", "ref-2", "http://localhost/notify", "POST",
                request.headers(), request.body(), DeliveryStatus.MANUALLY_HANDLED,
                now, now, null, now, 10, 10, now.plusSeconds(24 * 3600), 30, "failed");
        String manualLine = codec.notificationLine(manualHandled);
        NotificationRequest manualParsed = codec.parseNotificationLine(manualLine);
        assert manualParsed.status() == DeliveryStatus.MANUALLY_HANDLED;

        ManualResolution resolution = new ManualResolution(
                "mr-1", "n-2", "ops-001", ManualResolution.ACTION_MARK_HANDLED, "handled offline", now);
        String resolutionLine = codec.manualResolutionLine(resolution);
        ManualResolution parsedResolution = codec.parseManualResolutionLine(resolutionLine);
        assert parsedResolution.operator().equals("ops-001");
    }
}
