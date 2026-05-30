package com.rcwxx.notification;

import com.rcwxx.notification.domain.DeliveryStatus;
import com.rcwxx.notification.domain.ManualResolution;
import com.rcwxx.notification.domain.NotificationRequest;
import com.rcwxx.notification.service.NotificationService;
import com.rcwxx.notification.storage.FileNotificationStore;

import java.nio.file.Path;

public class FileNotificationStoreTest {
    public static void main(String[] args) throws Exception {
        Path dataDir = TestSupport.tempDir("store");
        FileNotificationStore store = new FileNotificationStore(dataDir);
        NotificationService service = TestSupport.service(store);

        NotificationRequest saved = service.submitJson(TestSupport.submitJson("http://localhost:65530/notify")).notification();
        assert saved.status() == DeliveryStatus.PENDING;
        assert saved.retryDeadlineAt() != null;

        FileNotificationStore reloaded = new FileNotificationStore(dataDir);
        NotificationRequest loaded = reloaded.findById(saved.id()).orElseThrow(AssertionError::new);
        assert loaded.id().equals(saved.id());
        assert loaded.supplierId().equals("crm");
        assert loaded.status() == DeliveryStatus.PENDING;
        assert loaded.retryDeadlineAt().equals(saved.retryDeadlineAt());

        ManualResolution resolution = new ManualResolution(
                "mr-1",
                saved.id(),
                "ops-001",
                ManualResolution.ACTION_RETRY,
                "retry after fix",
                saved.createdAt());
        reloaded.appendManualResolution(resolution);

        FileNotificationStore reloadedAgain = new FileNotificationStore(dataDir);
        assert reloadedAgain.manualResolutionsFor(saved.id()).size() == 1;
        assert reloadedAgain.manualResolutionsFor(saved.id()).get(0).operator().equals("ops-001");
    }
}
