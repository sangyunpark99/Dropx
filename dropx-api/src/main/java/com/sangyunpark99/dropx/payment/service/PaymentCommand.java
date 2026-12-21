package com.sangyunpark99.dropx.payment.service;

public record PaymentCommand(
        String paymentKey,
        Long orderId,
        long amount
) {
}