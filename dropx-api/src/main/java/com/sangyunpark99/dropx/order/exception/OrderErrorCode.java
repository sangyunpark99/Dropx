package com.sangyunpark99.dropx.order.exception;

import com.sangyunpark99.dropx.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum OrderErrorCode implements ErrorCode {

    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "O001", "존재하지 않는 주문입니다."),
    EMPTY_ORDER_ITEMS(HttpStatus.BAD_REQUEST, "O002", "주문 항목이 비어 있습니다."),
    INVALID_ORDER_STATUS(HttpStatus.CONFLICT, "O003", "결제할 수 없는 주문 상태입니다."),
    ORDER_ACCESS_DENIED(HttpStatus.FORBIDDEN, "O004", "본인의 주문만 결제할 수 있습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
