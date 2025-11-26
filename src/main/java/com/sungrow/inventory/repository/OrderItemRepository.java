package com.sungrow.inventory.repository;

import com.sungrow.inventory.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderId(Long orderId);

    List<OrderItem> findByProductId(Long productId);

    @Query("SELECT oi.product.id as productId, oi.product.name as productName, " +
           "SUM(oi.quantity) as totalQuantitySold, SUM(oi.subtotal) as totalRevenue " +
           "FROM OrderItem oi " +
           "WHERE oi.order.createdAt BETWEEN :start AND :end " +
           "GROUP BY oi.product.id " +
           "ORDER BY totalRevenue DESC")
    List<Object[]> getSalesReport(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

}
