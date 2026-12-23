package com.sangyunpark99.pgapi.payment.exception;

import com.sangyunpark99.pgapi.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PaymentErrorCode implements ErrorCode {

    PAYMENT_KEY_CONFLICT(HttpStatus.CONFLICT, "P001", "이미 다른 결제 요청에 사용된 paymentKey입니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
