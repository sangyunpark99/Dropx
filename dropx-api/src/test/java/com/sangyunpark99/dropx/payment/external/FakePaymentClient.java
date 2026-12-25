package com.sangyunpark99.dropx.payment.external;

import com.sangyunpark99.dropx.payment.service.PaymentCommand;
import com.sangyunpark99.dropx.payment.service.PaymentResult;
import com.sangyunpark99.dropx.payment.service.PaymentResultStatus;
import org.springframework.context.annotation.Primary;

import static com.sangyunpark99.dropx.payment.service.PaymentResultStatus.*;

@Primary
public class FakePaymentClient implements PaymentClient{

    private PaymentResultStatus nextStatus = SUCCESS;

    @Override
    public PaymentResult pay(PaymentCommand command) {
        return switch(nextStatus) {
            case SUCCESS -> new PaymentResult(SUCCESS, "fake-tx-" + command.orderId(), null);
            case FAILED -> new PaymentResult(FAILED, null, "FAKE_DECLINED");
            case UNKNOWN -> new PaymentResult(UNKNOWN, null, "FAKE_TIMEOUT");
        };
    }

    public void willReturn(PaymentResultStatus status) {
        this.nextStatus = status;
    }
}