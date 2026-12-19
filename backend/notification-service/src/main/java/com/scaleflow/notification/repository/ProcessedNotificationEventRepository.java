package com.scaleflow.notification.repository;

import com.scaleflow.notification.domain.ProcessedNotificationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedNotificationEventRepository extends JpaRepository<ProcessedNotificationEvent, UUID> {
}
