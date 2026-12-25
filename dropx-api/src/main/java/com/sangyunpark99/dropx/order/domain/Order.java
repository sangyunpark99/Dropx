package com.sangyunpark99.dropx.order.domain;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.exception.OrderErrorCode;
import com.sangyunpark99.dropx.user.domain.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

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

    private long totalPrice;

    private OrderStatus orderStatus;

    @Column(nullable = false, unique = true, updatable = false, length = 36)
    private String paymentKey;

    private LocalDateTime createdAt;

    public Order(User user) {
        this.user = user;
        this.createdAt = LocalDateTime.now();
        this.orderStatus = OrderStatus.READY;
        this.paymentKey = UUID.randomUUID().toString();
    }

    public void addOrderItem(OrderItem orderItem) {

        if(orderItem.getOrder() == this) {
            return;
        }

        long newTotalPrice = Math.addExact(this.totalPrice, Math.multiplyExact(orderItem.getPrice(), orderItem.getQuantity()));

        orderItem.assignOrder(this);
        this.orderItems.add(orderItem);
        this.totalPrice = newTotalPrice;
    }

    public void validateOwner(Long userId) {
        if(userId == null || !Objects.equals(this.user.getId(), userId)) {
            throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
        }
    }

    public void startPayment() {

        if(this.orderStatus != OrderStatus.READY) {
            throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS);
        }
        this.orderStatus = OrderStatus.PAYMENT_PENDING;
    }

    public void pay() {
        if(this.orderStatus != OrderStatus.PAYMENT_PENDING)  {
            throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS);
        }

        this.orderStatus = OrderStatus.PAID;
    }

    public void failPayment() {
        if(this.orderStatus != OrderStatus.PAYMENT_PENDING) {
            throw new BusinessException(OrderErrorCode.INVALID_ORDER_STATUS);
        }

        this.orderStatus = OrderStatus.PAYMENT_FAILED;
    }
}
