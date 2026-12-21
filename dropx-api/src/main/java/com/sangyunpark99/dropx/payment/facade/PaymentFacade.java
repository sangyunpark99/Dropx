package com.sangyunpark99.dropx.payment.facade;

import com.sangyunpark99.dropx.payment.external.PaymentClient;
import com.sangyunpark99.dropx.payment.service.PaymentCommand;
import com.sangyunpark99.dropx.payment.service.PaymentResult;
import com.sangyunpark99.dropx.payment.service.PaymentTxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentFacade {

    private final PaymentTxService paymentTxService;
    private final PaymentClient paymentClient;

    public PaymentResult pay(Long orderId, Long userId){
        PaymentCommand command = paymentTxService.prepare(orderId, userId);

        PaymentResult result;

        try {
            result = paymentClient.pay(command);
        } catch (Exception e) {
            log.error("PG 호출 실패 orderId = {}", orderId, e);
            result = PaymentResult.unknown("PG_CALL_ERROR");
            return result;
        }

        paymentTxService.complete(orderId, result);
        return result;
    }
}
