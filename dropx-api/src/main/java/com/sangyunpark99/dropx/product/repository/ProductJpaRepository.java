package com.sangyunpark99.dropx.product.repository;

import com.sangyunpark99.dropx.product.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductJpaRepository extends JpaRepository<Product, Long> {
}
