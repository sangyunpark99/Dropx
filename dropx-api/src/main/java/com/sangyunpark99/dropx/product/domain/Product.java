package com.sangyunpark99.dropx.product.domain;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.product.exception.ProductErrorCode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@Table(name = "products")
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private String description;

    private int stock;

    private int price;

    private int reservedStock;

    private int availableStock;

    private LocalDateTime createdAt;

    public Product(String name, String description, int stock, int price) {

        checkPrice(price);
        checkStock(stock);
        checkName(name);
        checkDescription(description);

        this.stock = stock;
        this.availableStock = stock;
        this.name = name;
        this.description = description;
        this.createdAt = LocalDateTime.now();
        this.price = price;
    }

    public void reserve(int quantity) {
        if(quantity <= 0) {
            throw new IllegalArgumentException("수량은 1이상이어야 합니다.");
        }

        if(this.availableStock < quantity) {
            throw new BusinessException(ProductErrorCode.OUT_OF_STOCK);
        }

        this.reservedStock += quantity;
        this.availableStock -= quantity;
    }

    private void checkStock(int quantity) {
        if(quantity <= 0) {
            throw new IllegalArgumentException("올바른 재고를 입력해주세요.");
        }
    }

    private void checkPrice(int price) {
        if(price <= 0) {
            throw new IllegalArgumentException("올바른 가격을 입력해주세요.");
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
