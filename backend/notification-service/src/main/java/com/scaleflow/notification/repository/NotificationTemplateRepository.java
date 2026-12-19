package com.scaleflow.notification.repository;

import com.scaleflow.notification.domain.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, UUID> {
    boolean existsByTemplateCodeIgnoreCase(String templateCode);
    Optional<NotificationTemplate> findByTemplateCodeIgnoreCase(String templateCode);
}
