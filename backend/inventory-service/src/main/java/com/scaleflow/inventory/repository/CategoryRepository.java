package com.scaleflow.inventory.repository;

import com.scaleflow.inventory.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
    boolean existsByCodeIgnoreCase(String code);
}
