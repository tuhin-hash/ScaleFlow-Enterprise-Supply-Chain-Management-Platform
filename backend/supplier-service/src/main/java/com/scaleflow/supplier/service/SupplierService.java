package com.scaleflow.supplier.service;

import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.supplier.domain.AvailabilityStatus;
import com.scaleflow.supplier.domain.Supplier;
import com.scaleflow.supplier.domain.SupplierProduct;
import com.scaleflow.supplier.domain.SupplierStatus;
import com.scaleflow.supplier.dto.SupplierDtos.*;
import com.scaleflow.supplier.repository.SupplierProductRepository;
import com.scaleflow.supplier.repository.SupplierRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final SupplierProductRepository supplierProductRepository;

    public SupplierService(SupplierRepository supplierRepository, SupplierProductRepository supplierProductRepository) {
        this.supplierRepository = supplierRepository;
        this.supplierProductRepository = supplierProductRepository;
    }

    @Transactional
    public SupplierResponse register(CreateSupplierRequest req) {
        String code = req.supplierCode().trim().toUpperCase();
        if (supplierRepository.existsBySupplierCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Supplier with code '" + code + "' already exists");
        }
        Supplier supplier = new Supplier(
                UUID.randomUUID(), code, req.companyName().trim(), req.contactPerson().trim(),
                req.email().trim().toLowerCase(), req.phone().trim(), req.address().trim(),
                req.city().trim(), req.state() != null ? req.state().trim() : null,
                req.country().trim(), req.postalCode() != null ? req.postalCode().trim() : null
        );
        supplierRepository.save(supplier);
        return toResponse(supplier);
    }

    @Transactional
    public SupplierResponse update(UUID id, UpdateSupplierRequest req) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + id));
        supplier.updateDetails(
                req.companyName().trim(), req.contactPerson().trim(), req.email().trim().toLowerCase(),
                req.phone().trim(), req.address().trim(), req.city().trim(),
                req.state() != null ? req.state().trim() : null,
                req.country().trim(), req.postalCode() != null ? req.postalCode().trim() : null
        );
        supplierRepository.save(supplier);
        return toResponse(supplier);
    }

    @Transactional
    public SupplierResponse setStatus(UUID id, SupplierStatus status) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + id));
        supplier.changeStatus(status);
        supplierRepository.save(supplier);
        return toResponse(supplier);
    }

    @Transactional(readOnly = true)
    public SupplierResponse getById(UUID id) {
        return toResponse(supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + id)));
    }

    @Transactional(readOnly = true)
    public SupplierResponse getByCode(String code) {
        return toResponse(supplierRepository.findBySupplierCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with code: " + code)));
    }

    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> search(String companyName, String city, SupplierStatus status, Pageable pageable) {
        Specification<Supplier> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (companyName != null && !companyName.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("companyName")), "%" + companyName.trim().toLowerCase() + "%"));
            }
            if (city != null && !city.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("city")), "%" + city.trim().toLowerCase() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<SupplierResponse> page = supplierRepository.findAll(spec, pageable).map(this::toResponse);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional
    public SupplierProductResponse addProduct(UUID supplierId, AddSupplierProductRequest req) {
        if (!supplierRepository.existsById(supplierId)) {
            throw new ResourceNotFoundException("Supplier not found: " + supplierId);
        }
        if (supplierProductRepository.existsBySupplierIdAndProductId(supplierId, req.productId())) {
            throw new DuplicateResourceException("Product already exists in supplier catalogue");
        }
        SupplierProduct sp = new SupplierProduct(
                UUID.randomUUID(),
                supplierId,
                req.productId(),
                req.supplierSku().trim().toUpperCase(),
                req.unitCost().setScale(2, RoundingMode.HALF_UP),
                req.minimumOrderQuantity(),
                req.leadTimeDays(),
                req.availabilityStatus() != null ? req.availabilityStatus() : AvailabilityStatus.AVAILABLE
        );
        supplierProductRepository.save(sp);
        return toProductResponse(sp);
    }

    @Transactional
    public SupplierProductResponse updateProduct(UUID supplierId, UUID supplierProductId, UpdateSupplierProductRequest req) {
        SupplierProduct sp = supplierProductRepository.findById(supplierProductId)
                .filter(item -> item.getSupplierId().equals(supplierId))
                .orElseThrow(() -> new ResourceNotFoundException("Supplier product not found: " + supplierProductId));
        sp.updateTerms(
                req.unitCost().setScale(2, RoundingMode.HALF_UP),
                req.minimumOrderQuantity(),
                req.leadTimeDays(),
                req.availabilityStatus()
        );
        supplierProductRepository.save(sp);
        return toProductResponse(sp);
    }

    @Transactional(readOnly = true)
    public List<SupplierProductResponse> getCatalogue(UUID supplierId) {
        if (!supplierRepository.existsById(supplierId)) {
            throw new ResourceNotFoundException("Supplier not found: " + supplierId);
        }
        return supplierProductRepository.findAllBySupplierId(supplierId).stream().map(this::toProductResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SupplierProductResponse> findSuppliersForProduct(UUID productId) {
        return supplierProductRepository.findAllByProductId(productId).stream().map(this::toProductResponse).toList();
    }

    private SupplierResponse toResponse(Supplier s) {
        return new SupplierResponse(
                s.getId(), s.getSupplierCode(), s.getCompanyName(), s.getContactPerson(),
                s.getEmail(), s.getPhone(), s.getAddress(), s.getCity(), s.getState(),
                s.getCountry(), s.getPostalCode(), s.getStatus(), s.getCreatedAt(), s.getUpdatedAt()
        );
    }

    private SupplierProductResponse toProductResponse(SupplierProduct sp) {
        return new SupplierProductResponse(
                sp.getId(), sp.getSupplierId(), sp.getProductId(), sp.getSupplierSku(),
                sp.getUnitCost(), sp.getMinimumOrderQuantity(), sp.getLeadTimeDays(),
                sp.getAvailabilityStatus(), sp.getCreatedAt()
        );
    }
}
