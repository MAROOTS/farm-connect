package com.agriconnect.marketplace.repository;

import com.agriconnect.marketplace.entity.Order;
import com.agriconnect.marketplace.entity.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByMpesaCheckoutRequestId(String checkoutRequestId);
    List<Order> findByStatusAndCreatedAtBefore(OrderStatus status, LocalDateTime before);

    List<Order> findByBuyerId(String buyerId);

    List<Order> findByBuyerIdAndStatus(String buyerId, OrderStatus status);
}
