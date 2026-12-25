package com.ecommerce.service;

import com.ecommerce.entity.AuditLog;
import com.ecommerce.repository.AuditLogRepository;
import com.ecommerce.security.RequestInfo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/** Writes security-relevant audit entries in an independent transaction. */
@ApplicationScoped
public class AuditService {

    @Inject
    AuditLogRepository auditLogRepository;

    @Inject
    RequestInfo requestInfo;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void log(Long userId, String action, String entityType, String entityId, String details) {
        AuditLog log = new AuditLog();
        log.userId = userId;
        log.action = action;
        log.entityType = entityType;
        log.entityId = entityId;
        log.details = details != null && details.length() > 2000 ? details.substring(0, 2000) : details;
        log.ipAddress = requestInfo.clientIp();
        auditLogRepository.persist(log);
    }
}
