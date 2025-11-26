package com.sungrow.inventory.service;

import com.sungrow.inventory.dto.request.ProductRequest;
import com.sungrow.inventory.dto.response.ProductResponse;
import com.sungrow.inventory.entity.Product;
import com.sungrow.inventory.exception.ResourceNotFoundException;
import com.sungrow.inventory.mapper.ProductMapper;
import com.sungrow.inventory.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductMapper productMapper;

    @InjectMocks
    private ProductService productService;

    private Product testProduct;
    private ProductRequest testRequest;
    private ProductResponse testResponse;

    @BeforeEach
    void setUp() {
        testProduct = Product.builder()
                .id(1L)
                .name("Test Product")
                .price(BigDecimal.valueOf(99.99))
                .stockQuantity(50)
                .description("Test Description")
                .active(true)
                .build();

        testRequest = ProductRequest.builder()
                .name("Test Product")
                .price(BigDecimal.valueOf(99.99))
                .stockQuantity(50)
                .description("Test Description")
                .build();

        testResponse = ProductResponse.builder()
                .id(1L)
                .name("Test Product")
                .price(BigDecimal.valueOf(99.99))
                .stockQuantity(50)
                .description("Test Description")
                .active(true)
                .build();
    }

    @Test
    void createProduct_Success() {
        // Arrange
        when(productMapper.toEntity(testRequest)).thenReturn(testProduct);
        when(productRepository.save(any(Product.class))).thenReturn(testProduct);
        when(productMapper.toResponse(testProduct)).thenReturn(testResponse);

        // Act
        ProductResponse result = productService.createProduct(testRequest);

        // Assert
        assertNotNull(result);
        assertEquals("Test Product", result.getName());
        assertEquals(BigDecimal.valueOf(99.99), result.getPrice());
        verify(productRepository, times(1)).save(any(Product.class));
    }

    @Test
    void getProductById_Success() {
        // Arrange
        when(productRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(testProduct));
        when(productMapper.toResponse(testProduct)).thenReturn(testResponse);

        // Act
        ProductResponse result = productService.getProductById(1L);

        // Assert
        assertNotNull(result);
        assertEquals(1L, result.getId());
        assertEquals("Test Product", result.getName());
        verify(productRepository, times(1)).findByIdAndActiveTrue(1L);
    }

    @Test
    void getProductById_NotFound_ThrowsException() {
        // Arrange
        when(productRepository.findByIdAndActiveTrue(999L)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class, () -> {
            productService.getProductById(999L);
        });
        verify(productRepository, times(1)).findByIdAndActiveTrue(999L);
    }

    @Test
    void updateProduct_Success() {
        // Arrange
        when(productRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(testProduct));
        when(productRepository.save(any(Product.class))).thenReturn(testProduct);
        when(productMapper.toResponse(testProduct)).thenReturn(testResponse);

        // Act
        ProductResponse result = productService.updateProduct(1L, testRequest);

        // Assert
        assertNotNull(result);
        verify(productMapper, times(1)).updateEntity(testProduct, testRequest);
        verify(productRepository, times(1)).save(testProduct);
    }

    @Test
    void deleteProduct_Success() {
        // Arrange
        when(productRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(testProduct));
        when(productRepository.save(any(Product.class))).thenReturn(testProduct);

        // Act
        productService.deleteProduct(1L);

        // Assert
        verify(productRepository, times(1)).findByIdAndActiveTrue(1L);
        verify(productRepository, times(1)).save(testProduct);
        assertFalse(testProduct.getActive());
    }

    @Test
    void updateStock_Success() {
        // Arrange
        when(productRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(testProduct));
        when(productRepository.save(any(Product.class))).thenReturn(testProduct);
        when(productMapper.toResponse(testProduct)).thenReturn(testResponse);

        // Act
        ProductResponse result = productService.updateStock(1L, 100);

        // Assert
        assertNotNull(result);
        assertEquals(100, testProduct.getStockQuantity());
        verify(productRepository, times(1)).save(testProduct);
    }
}
