package com.rcwxx.notification;

import com.rcwxx.notification.api.JsonCodec;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.service.RetryPolicy;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.time.Instant;

public class NotificationValidationTest {
    public static void main(String[] args) throws Exception {
        NotificationService service = TestSupport.service(new FileNotificationStore(TestSupport.tempDir("validation")));

        assertInvalid(service, "{}");
        assertInvalid(service, TestSupport.submitJson("ftp://localhost/notify"));
        assertInvalid(service, TestSupport.submitJson("http://localhost/notify").replace("\"method\":\"POST\"", "\"method\":\"GET\""));

        NotificationRequest defaults = new JsonCodec().parseSubmitRequest(
                TestSupport.submitJsonWithDefaults("http://localhost/notify"),
                "n-default",
                Instant.parse("2026-05-29T08:00:00Z"));
        assert defaults.maxAttempts() == JsonCodec.DEFAULT_MAX_ATTEMPTS;
    }

    private static void assertInvalid(NotificationService service, String json) throws Exception {
        try {
            service.submitJson(json);
            throw new AssertionError("invalid notification should fail");
        } catch (NotificationService.InvalidNotificationException expected) {
            assert expected.getMessage() != null;
        }
    }
}
