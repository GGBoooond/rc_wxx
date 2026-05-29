package com.rcwxx.notification.service;

public class DuplicateGuard {
    public String key(String supplierId, String businessReferenceId) {
        return normalize(supplierId) + "::" + normalize(businessReferenceId);
    }

    public boolean sameBusinessEvent(String supplierId, String businessReferenceId, String otherSupplierId, String otherBusinessReferenceId) {
        return key(supplierId, businessReferenceId).equals(key(otherSupplierId, otherBusinessReferenceId));
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
