package com.sangyunpark99.dropx.product.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue
    private Long id;

    private String name;

    private String description;

    private int stock;

    private LocalDateTime createdAt;

    public Product(String name, String description, int stock) {

        checkStock(stock);
        checkName(name);
        checkDescription(description);

        this.stock = stock;
        this.name = name;
        this.description = description;
        this.createdAt = LocalDateTime.now();
    }

    private void checkStock(int quantity) {
        if(quantity <= 0) {
            throw new IllegalArgumentException("올바른 재고를 입력해주세요.");
        }
    }

    private void checkName(String name) {
        if(name == null || name.isBlank()) {
            throw new IllegalArgumentException("올바른 이름을 입력해주세요.");
        }
    }

    private void checkDescription(String description) {
        if(description == null || description.isBlank()) {
            throw new IllegalArgumentException("올바른 설명란을 입력해주세요.");
        }

        if(description.length() > 100) {
            throw new IllegalArgumentException("설명란은 100글자 이하여야 합니다.");
        }
    }
}
