package com.scaleflow.inventory.repository;

import com.scaleflow.inventory.domain.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, UUID> {
    Optional<InventoryItem> findByProductIdAndWarehouseId(UUID productId, UUID warehouseId);
    List<InventoryItem> findAllByProductId(UUID productId);
}
