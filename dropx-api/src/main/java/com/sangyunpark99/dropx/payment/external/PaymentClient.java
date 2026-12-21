package com.sangyunpark99.dropx.payment.external;

import com.sangyunpark99.dropx.payment.service.PaymentCommand;
import com.sangyunpark99.dropx.payment.service.PaymentResult;

public interface PaymentClient {

    PaymentResult pay(PaymentCommand paymentCommand);
}
