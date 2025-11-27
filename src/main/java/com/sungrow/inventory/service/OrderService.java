package com.sungrow.inventory.service;

import com.sungrow.inventory.dto.request.OrderItemRequest;
import com.sungrow.inventory.dto.request.OrderRequest;
import com.sungrow.inventory.dto.response.OrderResponse;
import com.sungrow.inventory.entity.Order;
import com.sungrow.inventory.entity.OrderItem;
import com.sungrow.inventory.entity.Product;
import com.sungrow.inventory.enums.OrderStatus;
import com.sungrow.inventory.exception.InsufficientStockException;
import com.sungrow.inventory.exception.InvalidOrderStateException;
import com.sungrow.inventory.exception.ResourceNotFoundException;
import com.sungrow.inventory.mapper.OrderMapper;
import com.sungrow.inventory.repository.OrderItemRepository;
import com.sungrow.inventory.repository.OrderRepository;
import com.sungrow.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderMapper orderMapper;

    // Uses SERIALIZABLE isolation + pessimistic locking to prevent overselling
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public OrderResponse createOrder(OrderRequest request) {
        log.info("Creating new order with {} items", request.getItems().size());

        Order order = Order.builder()
                .orderNumber(generateOrderNumber())
                .status(OrderStatus.CREATED)
                .totalAmount(BigDecimal.ZERO)
                .notes(request.getNotes())
                .build();

        Order savedOrder = orderRepository.save(order);

        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (OrderItemRequest itemRequest : request.getItems()) {
            // Acquire row lock to prevent concurrent stock modifications
            Product product = productRepository.findByIdWithLock(itemRequest.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found with ID: " + itemRequest.getProductId()));

            if (product.getStockQuantity() < itemRequest.getQuantity()) {
                throw new InsufficientStockException(
                        String.format("Insufficient stock for product '%s'. Available: %d, Requested: %d",
                                product.getName(), product.getStockQuantity(), itemRequest.getQuantity()));
            }

            product.setStockQuantity(product.getStockQuantity() - itemRequest.getQuantity());
            productRepository.save(product);

            OrderItem orderItem = OrderItem.builder()
                    .order(savedOrder)
                    .product(product)
                    .quantity(itemRequest.getQuantity())
                    .unitPrice(product.getPrice())
                    .build();
            orderItem.calculateSubtotal();

            orderItems.add(orderItem);
            totalAmount = totalAmount.add(orderItem.getSubtotal());
        }

        orderItemRepository.saveAll(orderItems);

        savedOrder.setTotalAmount(totalAmount);
        savedOrder = orderRepository.save(savedOrder);

        log.info("Order created: {} with total amount: {}", savedOrder.getOrderNumber(), savedOrder.getTotalAmount());

        return orderMapper.toResponse(savedOrder, orderItems);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        log.info("Fetching order with ID: {}", id);
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
        List<OrderItem> orderItems = orderItemRepository.findByOrderId(id);
        return orderMapper.toResponse(order, orderItems);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders() {
        log.info("Fetching all orders");
        return orderRepository.findAll().stream()
                .map(order -> {
                    List<OrderItem> orderItems = orderItemRepository.findByOrderId(order.getId());
                    return orderMapper.toResponse(order, orderItems);
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByStatus(OrderStatus status) {
        log.info("Fetching orders with status: {}", status);
        return orderRepository.findByStatus(status).stream()
                .map(order -> {
                    List<OrderItem> orderItems = orderItemRepository.findByOrderId(order.getId());
                    return orderMapper.toResponse(order, orderItems);
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long id, OrderStatus newStatus) {
        log.info("Updating order {} to status: {}", id, newStatus);
        if (newStatus == OrderStatus.CANCELLED) {
            cancelOrder(id);
        }
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
        if (!order.getStatus().canTransitionTo(newStatus)) {
            throw new InvalidOrderStateException(
                    String.format("Invalid state transition from %s to %s", order.getStatus(), newStatus));
        }

        order.setStatus(newStatus);
        Order updatedOrder = orderRepository.save(order);
        log.info("Order status updated: {} -> {}", id, newStatus);

        List<OrderItem> orderItems = orderItemRepository.findByOrderId(id);
        return orderMapper.toResponse(updatedOrder, orderItems);
    }

    @Transactional
    public void cancelOrder(Long id) {
        log.info("Cancelling order: {}", id);
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));

        if (!order.getStatus().canTransitionTo(OrderStatus.CANCELLED)) {
            throw new InvalidOrderStateException(
                    String.format("Cannot cancel order in %s status", order.getStatus()));
        }

        List<OrderItem> orderItems = orderItemRepository.findByOrderId(id);

        // Return stock to inventory
        for (OrderItem item : orderItems) {
            Product product = item.getProduct();
            product.setStockQuantity(product.getStockQuantity() + item.getQuantity());
            productRepository.save(product);
        }

        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);
        log.info("Order cancelled and stock restored: {}", id);
    }


    private String generateOrderNumber() {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")); //milliseconds
        return "ORD-" + timestamp + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
