package com.jprobe.server.audit;

import org.springframework.stereotype.Service;

/**
 * 操作审计服务（MVP）。
 */
@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void record(String instanceId, String capabilityId, String operator, String status) {
        AuditLogEntity log = new AuditLogEntity();
        log.setInstanceId(instanceId);
        log.setCapabilityId(capabilityId);
        log.setOperator(operator == null ? "anonymous" : operator);
        log.setStatus(status);
        repository.save(log);
    }
}
