package com.scaleflow.supplier.repository;

import com.scaleflow.supplier.domain.SupplierProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupplierProductRepository extends JpaRepository<SupplierProduct, UUID> {
    boolean existsBySupplierIdAndProductId(UUID supplierId, UUID productId);
    List<SupplierProduct> findAllBySupplierId(UUID supplierId);
    List<SupplierProduct> findAllByProductId(UUID productId);
}
