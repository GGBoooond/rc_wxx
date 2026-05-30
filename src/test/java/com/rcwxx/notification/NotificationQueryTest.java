package com.rcwxx.notification;

import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.time.Instant;

public class NotificationQueryTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("query"));
        NotificationService service = TestSupport.service(store);
        NotificationRequest notification = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify")).notification();

        assert service.findById(notification.id()).isPresent();
        assert service.list(DeliveryStatus.PENDING, "crm", null, null, null).size() == 1;
        assert service.list(DeliveryStatus.DELIVERED, "crm", null, null, null).isEmpty();
        assert service.list(null, "other", null, null, null).isEmpty();

        assert service.list(null, null, "subscription-1", null, null).size() == 1;
        Instant from = Instant.parse("2026-05-29T07:00:00Z");
        Instant to = Instant.parse("2026-05-29T09:00:00Z");
        assert service.list(null, null, null, from, to).size() == 1;
        assert service.list(null, null, null, to.plusSeconds(1), null).isEmpty();
    }
}
