package com.scaleflow.inventory.service;

import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.inventory.domain.Category;
import com.scaleflow.inventory.domain.Product;
import com.scaleflow.inventory.dto.InventoryDtos.CreateProductRequest;
import com.scaleflow.inventory.dto.InventoryDtos.ProductResponse;
import com.scaleflow.inventory.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryService categoryService;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository, categoryService);
    }

    @Test
    void create_normalizesSkuAndSavesProduct() {
        UUID catId = UUID.randomUUID();
        Category category = new Category(catId, "ELEC", "Electronics", "Electronic goods");
        when(productRepository.existsBySkuIgnoreCase("SKU-100")).thenReturn(false);
        when(categoryService.getEntity(catId)).thenReturn(category);

        ProductResponse response = productService.create(new CreateProductRequest(
                " sku-100 ",
                "Industrial Sensor",
                "High precision sensor",
                catId,
                new BigDecimal("49.99")
        ));

        assertThat(response.sku()).isEqualTo("SKU-100");
        assertThat(response.categoryName()).isEqualTo("Electronics");
        verify(productRepository).save(any(Product.class));
    }

    @Test
    void create_duplicateSkuThrowsConflict() {
        when(productRepository.existsBySkuIgnoreCase("SKU-100")).thenReturn(true);

        assertThatThrownBy(() -> productService.create(new CreateProductRequest(
                "SKU-100", "Sensor", null, UUID.randomUUID(), BigDecimal.TEN
        ))).isInstanceOf(DuplicateResourceException.class);

        verify(productRepository, never()).save(any());
    }

    @Test
    void deactivate_marksProductInactive() {
        UUID id = UUID.randomUUID();
        Category category = new Category(UUID.randomUUID(), "ELEC", "Electronics", null);
        Product product = new Product(id, "SKU-200", "Valve", null, category, BigDecimal.ONE);
        when(productRepository.findById(id)).thenReturn(Optional.of(product));

        productService.deactivate(id);

        assertThat(product.isActive()).isFalse();
        verify(productRepository).save(product);
    }
}
