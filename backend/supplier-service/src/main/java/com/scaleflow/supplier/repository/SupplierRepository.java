package com.scaleflow.supplier.repository;

import com.scaleflow.supplier.domain.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier, UUID>, JpaSpecificationExecutor<Supplier> {
    boolean existsBySupplierCodeIgnoreCase(String supplierCode);
    Optional<Supplier> findBySupplierCodeIgnoreCase(String supplierCode);
}
