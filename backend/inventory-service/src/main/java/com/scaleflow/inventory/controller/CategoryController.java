package com.scaleflow.inventory.controller;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.inventory.dto.InventoryDtos.CategoryResponse;
import com.scaleflow.inventory.dto.InventoryDtos.CreateCategoryRequest;
import com.scaleflow.inventory.service.CategoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<CategoryResponse>> create(
            @Valid @RequestBody CreateCategoryRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(categoryService.create(request), httpRequest.getRequestURI()));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> listAll(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.ok(categoryService.listAll(), httpRequest.getRequestURI()));
    }
}
