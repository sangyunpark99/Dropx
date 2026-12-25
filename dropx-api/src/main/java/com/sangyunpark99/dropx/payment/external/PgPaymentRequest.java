package com.sangyunpark99.dropx.payment.external;

import com.sangyunpark99.dropx.payment.service.PaymentCommand;

public record PgPaymentRequest(
        String paymentKey,
        String orderId,
        long amount
) {
    public static PgPaymentRequest from(PaymentCommand command) {
        return new PgPaymentRequest(
                command.paymentKey(),
                String.valueOf(command.orderId()),
                command.amount()
        );
    }
}
