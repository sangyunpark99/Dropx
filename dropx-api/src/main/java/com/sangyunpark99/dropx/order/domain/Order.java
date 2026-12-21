package com.sangyunpark99.dropx.order.domain;

import com.sangyunpark99.dropx.user.domain.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Table(name = "orders")
@NoArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST, orphanRemoval = true)
    private final List<OrderItem> orderItems = new ArrayList<>();

    private OrderStatus orderStatus;

    private LocalDateTime createdAt;

    public Order(User user) {
        this.user = user;
        this.createdAt = LocalDateTime.now();
        this.orderStatus = OrderStatus.READY;
    }

    public void addOrderItem(OrderItem orderItem) {

        if(orderItem.getOrder() == this) {
            return;
        }

        if(orderItem.getOrder() != null) {
            throw new IllegalArgumentException("이미 다른 주문에 속한 항목입니다.");
        }

        this.orderItems.add(orderItem);
        orderItem.assignOrder(this);
    }
}
