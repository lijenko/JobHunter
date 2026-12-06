package com.jobhunter.shared.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Registro de auditoria de ações relevantes (perfil, candidaturas, IA). Nunca grava segredos. */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void record(String action, String entityType, Object entityId, String details) {
        try {
            repository.save(new AuditLog(action, entityType, entityId == null ? null : entityId.toString(), details));
        } catch (Exception e) {
            log.warn("Falha ao gravar auditoria {} {}: {}", action, entityType, e.getMessage());
        }
    }
}
