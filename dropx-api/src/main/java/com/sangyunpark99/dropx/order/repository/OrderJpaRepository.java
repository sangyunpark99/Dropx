package com.sangyunpark99.dropx.order.repository;

import com.sangyunpark99.dropx.order.domain.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderJpaRepository extends JpaRepository<Order, Long> {
}
