package com.scaleflow.inventory.service;

import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.inventory.domain.Category;
import com.scaleflow.inventory.domain.Product;
import com.scaleflow.inventory.dto.InventoryDtos.*;
import com.scaleflow.inventory.repository.ProductRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ProductService {

    public static final String PRODUCTS_CACHE = "products";

    private final ProductRepository productRepository;
    private final CategoryService categoryService;

    public ProductService(ProductRepository productRepository, CategoryService categoryService) {
        this.productRepository = productRepository;
        this.categoryService = categoryService;
    }

    @Transactional
    @CacheEvict(value = PRODUCTS_CACHE, allEntries = true)
    public ProductResponse create(CreateProductRequest request) {
        String normalizedSku = request.sku().trim().toUpperCase();
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new DuplicateResourceException("Product with SKU '" + normalizedSku + "' already exists");
        }
        Category category = categoryService.getEntity(request.categoryId());
        Product product = new Product(
                UUID.randomUUID(),
                normalizedSku,
                request.name().trim(),
                request.description() != null ? request.description().trim() : null,
                category,
                request.unitPrice()
        );
        productRepository.save(product);
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = PRODUCTS_CACHE, key = "#id")
    public ProductResponse getById(UUID id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        return toResponse(product);
    }

    @Transactional
    @CacheEvict(value = PRODUCTS_CACHE, allEntries = true)
    public ProductResponse update(UUID id, UpdateProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        Category category = categoryService.getEntity(request.categoryId());
        product.update(
                request.name().trim(),
                request.description() != null ? request.description().trim() : null,
                category,
                request.unitPrice(),
                request.active()
        );
        productRepository.save(product);
        return toResponse(product);
    }

    @Transactional
    @CacheEvict(value = PRODUCTS_CACHE, allEntries = true)
    public void deactivate(UUID id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        product.deactivate();
        productRepository.save(product);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(
            String query,
            UUID categoryId,
            Boolean active,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Pageable pageable
    ) {
        Specification<Product> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern)
                ));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("unitPrice"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("unitPrice"), maxPrice));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<ProductResponse> page = productRepository.findAll(spec, pageable).map(this::toResponse);
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    private ProductResponse toResponse(Product p) {
        return new ProductResponse(
                p.getId(),
                p.getSku(),
                p.getName(),
                p.getDescription(),
                p.getCategory().getId(),
                p.getCategory().getName(),
                p.getUnitPrice(),
                p.isActive(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
