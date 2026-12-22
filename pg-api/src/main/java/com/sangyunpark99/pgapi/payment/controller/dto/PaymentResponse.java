package com.sangyunpark99.pgapi.payment.controller.dto;

import com.sangyunpark99.pgapi.payment.domain.Payment;
import com.sangyunpark99.pgapi.payment.domain.PaymentStatus;

public record PaymentResponse(
        String paymentKey,
        String orderId,
        long amount,
        PaymentStatus status,
        String failureReason
) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getPaymentKey(), p.getOrderId(),
                p.getAmount(), p.getStatus(), p.getFailureReason());
    }
}
