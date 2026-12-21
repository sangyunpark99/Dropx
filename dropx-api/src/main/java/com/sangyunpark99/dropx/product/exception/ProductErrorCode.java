package com.sangyunpark99.dropx.product.exception;

import com.sangyunpark99.dropx.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ProductErrorCode implements ErrorCode {

    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "P001", "존재하지 않는 상품입니다."),
    OUT_OF_STOCK(HttpStatus.CONFLICT, "P002", "상품 재고가 부족합니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
