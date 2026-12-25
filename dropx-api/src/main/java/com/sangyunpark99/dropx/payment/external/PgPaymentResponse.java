package com.sangyunpark99.dropx.payment.external;

public record PgPaymentResponse(
        String paymentKey,
        String status,
        String failureReason
) {
}
