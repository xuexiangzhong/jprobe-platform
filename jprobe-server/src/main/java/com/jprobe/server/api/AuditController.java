package com.jprobe.server.api;

import com.jprobe.server.audit.AuditLogEntity;
import com.jprobe.server.audit.AuditLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditLogRepository repository;

    public AuditController(AuditLogRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/logs")
    public Map<String, Object> listLogs(@RequestParam(defaultValue = "100") int limit) {
        int size = Math.min(Math.max(limit, 1), 500);
        List<AuditLogEntity> logs = repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, size));
        return Map.of("logs", logs, "total", logs.size());
    }
}
