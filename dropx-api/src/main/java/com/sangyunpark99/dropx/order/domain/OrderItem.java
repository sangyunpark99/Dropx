package com.sangyunpark99.dropx.order.domain;

import com.sangyunpark99.dropx.product.domain.Product;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JoinColumn(name = "order_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private Order order;

    @JoinColumn(name = "product_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private Product product;

    private int quantity;

    private int orderPrice;

    private LocalDateTime createdAt;

    public OrderItem(Product product, int quantity, int orderPrice) {
        this.product = product;
        this.quantity = quantity;
        this.orderPrice = orderPrice;
        this.createdAt = LocalDateTime.now();
    }

    void assignOrder(Order order) {
        if(this.order != null && this.order != order) {
            throw new IllegalArgumentException("이미 다른 주문에 속한 항목입니다.");
        }
        this.order = order;
    }
}