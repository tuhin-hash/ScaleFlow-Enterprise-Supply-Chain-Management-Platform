package com.scaleflow.supplier.repository;

import com.scaleflow.supplier.domain.PurchaseOrderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PurchaseOrderStatusHistoryRepository extends JpaRepository<PurchaseOrderStatusHistory, UUID> {
    List<PurchaseOrderStatusHistory> findAllByPurchaseOrderIdOrderByCreatedAtAsc(UUID purchaseOrderId);
}
