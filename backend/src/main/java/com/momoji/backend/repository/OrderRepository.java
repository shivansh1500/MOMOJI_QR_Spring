package com.momoji.backend.repository;

import com.momoji.backend.model.Order;
import com.momoji.backend.model.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface OrderRepository extends MongoRepository<Order, String> {
    List<Order> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    Page<Order> findByStatus(OrderStatus status, Pageable pageable);

    long countBySessionIdAndStatusNot(String sessionId, OrderStatus status);

    List<Order> findBySessionIdAndStatusIn(String sessionId, Collection<OrderStatus> statuses);
}
