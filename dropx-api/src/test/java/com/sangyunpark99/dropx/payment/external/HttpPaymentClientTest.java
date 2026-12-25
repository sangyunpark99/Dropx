package com.sangyunpark99.dropx.payment.external;

import com.sangyunpark99.dropx.payment.external.config.PgClientConfig;
import com.sangyunpark99.dropx.payment.service.PaymentCommand;
import com.sangyunpark99.dropx.payment.service.PaymentResult;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class HttpPaymentClientTest {

    private static final Duration TIMEOUT = Duration.ofMillis(500);
    private static final PaymentCommand COMMAND = new PaymentCommand("order-1", 1L, 50_000);

    private HttpServer pgServer;
    private HttpPaymentClient httpPaymentClient;

    private volatile String requestMethod;
    private volatile String requestBody;

    @BeforeEach
    void setUp() throws IOException {
        pgServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        pgServer.start();

        String baseUrl = "http://localhost:" + pgServer.getAddress().getPort();
        PgProperties properties = new PgProperties(baseUrl, TIMEOUT, TIMEOUT);
        httpPaymentClient = new HttpPaymentClient(new PgClientConfig().pgRestClient(properties));
    }

    @AfterEach
    void tearDown() {
        pgServer.stop(0);
    }

    @Test
    void 결제_정보를_PG_요청_형식으로_보낸다() {
        pgResponds(200, "{\"paymentKey\":\"order-1\",\"status\":\"APPROVED\"}");

        httpPaymentClient.pay(COMMAND);

        assertThat(requestMethod).isEqualTo("POST");
        assertThat(requestBody)
                .contains("\"paymentKey\":\"order-1\"")
                .contains("\"orderId\":\"1\"")
                .contains("\"amount\":50000");
    }

    @Test
    void PG가_승인하면_SUCCESS와_paymentKey를_반환한다() {
        pgResponds(200, """
                {"paymentKey":"order-1","orderId":"1","amount":50000,"status":"APPROVED","failureReason":null}
                """);

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.success("order-1"));
    }

    @Test
    void PG가_결제를_거절하면_FAILED와_거절_사유를_반환한다() {
        pgResponds(200, """
                {"paymentKey":"order-1","orderId":"1","amount":50000,"status":"FAILED","failureReason":"DECLINED"}
                """);

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.failed("DECLINED"));
    }

    @Test
    void PG가_400을_응답하면_FAILED를_반환한다() {
        pgResponds(400, "{\"code\":\"G001\",\"message\":\"잘못된 요청입니다.\"}");

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.failed("PG_INVALID_REQUEST"));
    }

    @ParameterizedTest
    @CsvSource({"404, G005", "409, P001", "500, G002", "503, G002"})
    void 결제_여부를_확신할_수_없는_오류_응답이면_UNKNOWN을_반환한다(int httpStatus, String code) {
        pgResponds(httpStatus, "{\"code\":\"" + code + "\"}");

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.unknown("PG_CALL_ERROR"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"paymentKey\":\"order-1\",\"status\":\"CANCELED\"}", "{\"paymentKey\":\"order-1\"}", ""})
    void 알_수_없는_상태값이거나_상태값이_없으면_UNKNOWN을_반환한다(String body) {
        pgResponds(200, body);

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.unknown("PG_INVALID_RESPONSE"));
    }

    @Test
    void 응답_본문을_해석할_수_없으면_UNKNOWN을_반환한다() {
        pgResponds(200, "not-json");

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.unknown("PG_CALL_ERROR"));
    }

    @Test
    void PG_응답이_타임아웃보다_늦으면_기다리지_않고_UNKNOWN을_반환한다() {
        CountDownLatch release = new CountDownLatch(1);
        pgServer.createContext("/api/v1/payments", exchange -> {
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        long startedAt = System.nanoTime();
        PaymentResult result = httpPaymentClient.pay(COMMAND);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
        release.countDown();

        assertThat(result).isEqualTo(PaymentResult.unknown("PG_CALL_ERROR"));
        assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void PG_서버에_연결할_수_없으면_UNKNOWN을_반환한다() {
        pgServer.stop(0);

        assertThat(httpPaymentClient.pay(COMMAND)).isEqualTo(PaymentResult.unknown("PG_CALL_ERROR"));
    }

    private void pgResponds(int httpStatus, String body) {
        pgServer.createContext("/api/v1/payments", exchange -> {
            requestMethod = exchange.getRequestMethod();
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(httpStatus, response.length == 0 ? -1 : response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
    }
}
