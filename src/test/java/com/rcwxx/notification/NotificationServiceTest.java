package com.rcwxx.notification;

import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

public class NotificationServiceTest {
    public static void main(String[] args) throws Exception {
        FileNotificationStore store = new FileNotificationStore(TestSupport.tempDir("service"));
        NotificationService service = TestSupport.service(store);

        NotificationService.SubmissionResult first = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify"));
        NotificationService.SubmissionResult second = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify"));

        NotificationRequest notification = first.notification();
        assert !first.duplicate();
        assert second.duplicate();
        assert second.notification().id().equals(notification.id());
        assert store.list(null, null).size() == 1;
    }
}
