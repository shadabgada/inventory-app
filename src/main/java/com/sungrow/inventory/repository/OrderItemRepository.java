package com.sungrow.inventory.repository;

import com.sungrow.inventory.dto.report.SalesReportResponse;
import com.sungrow.inventory.dto.report.SalesReportResponseTest;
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

    @Query(value = "SELECT oi.product_id , p.name, sum(oi.quantity), sum(oi.subtotal)  \n" +
            "from order_items oi left join products p on oi.product_id = p.id \n" +
            "where oi.created_at BETWEEN :start AND :end " +
            "group by oi.product_id ", nativeQuery = true)
    List<SalesReportResponse> getSalesReport(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

}
