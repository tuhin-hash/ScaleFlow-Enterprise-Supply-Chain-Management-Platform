package com.scaleflow.inventory.service;

import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.inventory.domain.Warehouse;
import com.scaleflow.inventory.dto.InventoryDtos.CreateWarehouseRequest;
import com.scaleflow.inventory.dto.InventoryDtos.WarehouseResponse;
import com.scaleflow.inventory.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;

    public WarehouseService(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    @Transactional
    public WarehouseResponse create(CreateWarehouseRequest request) {
        String normalizedCode = request.code().trim().toUpperCase();
        if (warehouseRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Warehouse with code '" + normalizedCode + "' already exists");
        }
        Warehouse warehouse = new Warehouse(
                UUID.randomUUID(),
                normalizedCode,
                request.name().trim(),
                request.location().trim()
        );
        warehouseRepository.save(warehouse);
        return toResponse(warehouse);
    }

    @Transactional(readOnly = true)
    public List<WarehouseResponse> listAll() {
        return warehouseRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getById(UUID id) {
        Warehouse warehouse = warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found: " + id));
        return toResponse(warehouse);
    }

    private WarehouseResponse toResponse(Warehouse w) {
        return new WarehouseResponse(w.getId(), w.getCode(), w.getName(), w.getLocation(), w.isActive(), w.getCreatedAt());
    }
}
