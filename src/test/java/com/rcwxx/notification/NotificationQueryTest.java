package com.rcwxx.notification;

import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

public class NotificationQueryTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("query"));
        NotificationService service = TestSupport.service(store);
        NotificationRequest notification = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify")).notification();

        assert service.findById(notification.id()).isPresent();
        assert service.list(DeliveryStatus.PENDING, "crm").size() == 1;
        assert service.list(DeliveryStatus.DELIVERED, "crm").isEmpty();
        assert service.list(null, "other").isEmpty();
    }
}
