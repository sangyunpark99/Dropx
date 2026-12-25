package com.sangyunpark99.dropx.payment.external;

import com.sangyunpark99.dropx.payment.service.PaymentCommand;
import com.sangyunpark99.dropx.payment.service.PaymentResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Slf4j
@Component
@RequiredArgsConstructor
public class HttpPaymentClient implements PaymentClient {

    private final RestClient pgRestClient;

    @Override
    public PaymentResult pay(PaymentCommand command) {
        try {
            PgPaymentResponse response = pgRestClient.post()
                    .uri("/api/v1/payments")
                    .body(PgPaymentRequest.from(command))
                    .retrieve()
                    .body(PgPaymentResponse.class);

            return toResult(response);
        } catch (HttpClientErrorException.BadRequest e) {
            log.error("PG가 요청을 거절 paymentKey = {}, body = {}", command.paymentKey(), e.getResponseBodyAsString());
            return PaymentResult.failed("PG_INVALID_REQUEST");
        } catch (RestClientException e) {
            log.error("PG 결제 결과 확인 불가 paymentKey = {}", command.paymentKey(), e);
            return PaymentResult.unknown("PG_CALL_ERROR");
        }
    }

    private PaymentResult toResult(PgPaymentResponse response) {
        if (response == null || response.status() == null) {
            return PaymentResult.unknown("PG_INVALID_RESPONSE");
        }

        return switch (response.status()) {
            case "APPROVED" -> PaymentResult.success(response.paymentKey());
            case "FAILED" -> PaymentResult.failed(response.failureReason());
            default -> PaymentResult.unknown("PG_INVALID_RESPONSE");
        };
    }
}