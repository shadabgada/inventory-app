package com.sungrow.inventory.service;

import com.sungrow.inventory.dto.request.OrderItemRequest;
import com.sungrow.inventory.dto.request.OrderRequest;
import com.sungrow.inventory.dto.response.OrderResponse;
import com.sungrow.inventory.entity.Order;
import com.sungrow.inventory.entity.Product;
import com.sungrow.inventory.enums.OrderStatus;
import com.sungrow.inventory.exception.InsufficientStockException;
import com.sungrow.inventory.exception.InvalidOrderStateException;
import com.sungrow.inventory.exception.ResourceNotFoundException;
import com.sungrow.inventory.mapper.OrderMapper;
import com.sungrow.inventory.repository.OrderItemRepository;
import com.sungrow.inventory.repository.OrderRepository;
import com.sungrow.inventory.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private OrderMapper orderMapper;

    @InjectMocks
    private OrderService orderService;

    private Product testProduct;
    private Order testOrder;
    private OrderRequest orderRequest;

    @BeforeEach
    void setUp() {
        testProduct = Product.builder()
                .id(1L)
                .name("Test Product")
                .price(BigDecimal.valueOf(99.99))
                .stockQuantity(50)
                .active(true)
                .build();

        testOrder = Order.builder()
                .id(1L)
                .orderNumber("ORD-123")
                .status(OrderStatus.CREATED)
                .totalAmount(BigDecimal.valueOf(199.98))
                .build();

        OrderItemRequest itemRequest = OrderItemRequest.builder()
                .productId(1L)
                .quantity(2)
                .build();

        orderRequest = OrderRequest.builder()
                .items(List.of(itemRequest))
                .notes("Test order")
                .build();
    }

    @Test
    void createOrder_Success() {
        // Arrange
        when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(testProduct));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);
        when(orderItemRepository.saveAll(anyList())).thenReturn(Collections.emptyList());
        when(orderMapper.toResponse(any(Order.class), anyList())).thenReturn(new OrderResponse());

        // Act
        OrderResponse result = orderService.createOrder(orderRequest);

        // Assert
        assertNotNull(result);
        assertEquals(48, testProduct.getStockQuantity()); // 50 - 2
        verify(productRepository, times(1)).findByIdWithLock(1L);
        verify(productRepository, times(1)).save(testProduct);
        verify(orderRepository, times(2)).save(any(Order.class)); // Save twice: initial + total update
        verify(orderItemRepository, times(1)).saveAll(anyList());
    }

    @Test
    void createOrder_InsufficientStock_ThrowsException() {
        // Arrange
        testProduct.setStockQuantity(1); // Not enough for quantity=2
        when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.of(testProduct));

        // Act & Assert
        assertThrows(InsufficientStockException.class, () -> {
            orderService.createOrder(orderRequest);
        });
        verify(productRepository, times(1)).findByIdWithLock(1L);
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void createOrder_ProductNotFound_ThrowsException() {
        // Arrange
        when(productRepository.findByIdWithLock(1L)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class, () -> {
            orderService.createOrder(orderRequest);
        });
        verify(productRepository, times(1)).findByIdWithLock(1L);
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void updateOrderStatus_ValidTransition_Success() {
        // Arrange
        when(orderRepository.findById(1L)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);
        when(orderItemRepository.findByOrderId(1L)).thenReturn(Collections.emptyList());
        when(orderMapper.toResponse(any(Order.class), anyList())).thenReturn(new OrderResponse());

        // Act
        OrderResponse result = orderService.updateOrderStatus(1L, OrderStatus.PAID);

        // Assert
        assertNotNull(result);
        assertEquals(OrderStatus.PAID, testOrder.getStatus());
        verify(orderRepository, times(1)).save(testOrder);
        verify(orderItemRepository, times(1)).findByOrderId(1L);
    }

    @Test
    void updateOrderStatus_InvalidTransition_ThrowsException() {
        // Arrange
        testOrder.setStatus(OrderStatus.COMPLETED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(testOrder));

        // Act & Assert
        assertThrows(InvalidOrderStateException.class, () -> {
            orderService.updateOrderStatus(1L, OrderStatus.CREATED);
        });
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void getOrderById_NotFound_ThrowsException() {
        // Arrange
        when(orderRepository.findById(999L)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(ResourceNotFoundException.class, () -> {
            orderService.getOrderById(999L);
        });
    }
}
