package com.scaleflow.inventory.service;

import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.inventory.domain.Category;
import com.scaleflow.inventory.dto.InventoryDtos.CategoryResponse;
import com.scaleflow.inventory.dto.InventoryDtos.CreateCategoryRequest;
import com.scaleflow.inventory.repository.CategoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional
    public CategoryResponse create(CreateCategoryRequest request) {
        String normalizedCode = request.code().trim().toUpperCase();
        if (categoryRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Category with code '" + normalizedCode + "' already exists");
        }
        Category category = new Category(
                UUID.randomUUID(),
                normalizedCode,
                request.name().trim(),
                request.description() != null ? request.description().trim() : null
        );
        categoryRepository.save(category);
        return toResponse(category);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAll() {
        return categoryRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Category getEntity(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
    }

    private CategoryResponse toResponse(Category c) {
        return new CategoryResponse(c.getId(), c.getCode(), c.getName(), c.getDescription(), c.getCreatedAt());
    }
}
