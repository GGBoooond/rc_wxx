package com.rcwxx.notification;

import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

public class NotificationValidationTest {
    public static void main(String[] args) throws Exception {
        NotificationService service = TestSupport.service(new FileNotificationStore(TestSupport.tempDir("validation")));

        assertInvalid(service, "{}");
        assertInvalid(service, TestSupport.submitJson("ftp://localhost/notify"));
        assertInvalid(service, TestSupport.submitJson("http://localhost/notify").replace("\"method\":\"POST\"", "\"method\":\"GET\""));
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
