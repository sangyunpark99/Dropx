package com.sangyunpark99.dropx.payment;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest.Item;
import com.sangyunpark99.dropx.order.domain.OrderStatus;
import com.sangyunpark99.dropx.order.exception.OrderErrorCode;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
import com.sangyunpark99.dropx.order.service.OrderService;
import com.sangyunpark99.dropx.payment.external.FakePaymentClient;
import com.sangyunpark99.dropx.payment.facade.PaymentFacade;
import com.sangyunpark99.dropx.payment.service.PaymentCommand;
import com.sangyunpark99.dropx.payment.service.PaymentResult;
import com.sangyunpark99.dropx.payment.service.PaymentResultStatus;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.repository.ProductJpaRepository;
import com.sangyunpark99.dropx.user.domain.User;
import com.sangyunpark99.dropx.user.repository.UserJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class PaymentConcurrencyTest {

    private static final int THREAD_POOL_SIZE = 32;

    @Autowired
    private PaymentFacade paymentFacade;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserJpaRepository userJpaRepository;

    @Autowired
    private ProductJpaRepository productJpaRepository;

    @Autowired
    private OrderJpaRepository orderJpaRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private FakePaymentClient fakePaymentClient;

    @BeforeEach
    void setUp() {
        fakePaymentClient.willReturn(PaymentResultStatus.SUCCESS);
    }

    @AfterEach
    void tearDown() {
        fakePaymentClient.willReturn(PaymentResultStatus.SUCCESS);
        jdbcTemplate.update("delete from order_item");
        jdbcTemplate.update("delete from orders");
        jdbcTemplate.update("delete from products");
        jdbcTemplate.update("delete from users");
    }

    @Test
    void 같은_주문에_결제_요청이_동시에_여러번_와도_PG는_한번만_호출되고_재고는_한번만_확정된다() throws InterruptedException {
        User user = userJpaRepository.save(new User("사람"));
        Product hoodie = productJpaRepository.save(new Product("후드티", "설명", 10, 50_000));
        long orderId = orderService.createOrder(user.getId(), List.of(new Item(hoodie.getId(), 3)));

        int requestCount = 10;
        List<Callable<?>> tasks = new ArrayList<>();
        for (int i = 0; i < requestCount; i++) {
            tasks.add(() -> paymentFacade.pay(orderId, user.getId()));
        }

        ConcurrentResult result = runConcurrently(tasks);

        assertSoftly(softly -> {
            softly.assertThat(result.successCount()).as("결제 성공 응답 수").isEqualTo(1);
            softly.assertThat(result.errorCount(OrderErrorCode.INVALID_ORDER_STATUS))
                    .as("INVALID_ORDER_STATUS 로 거절된 수").isEqualTo(requestCount - 1);
            softly.assertThat(result.unexpectedErrors()).as("그 외 예외").isEmpty();

            softly.assertThat(findOrderStatus(orderId)).isEqualTo(OrderStatus.PAID);
            Product found = findProduct(hoodie.getId());
            softly.assertThat(found.getStock()).as("재고는 한 번만 차감").isEqualTo(7);
            softly.assertThat(found.getReservedStock()).isZero();
        });
        verify(fakePaymentClient, times(1)).pay(any());
    }

    @Test
    void 결제_확정_해제와_신규_주문이_같은_상품에_동시에_일어나도_재고가_맞는다() throws InterruptedException {
        int initialStock = 100;
        int pendingOrderCount = 30;
        int newOrderCount = 30;
        Product hoodie = productJpaRepository.save(new Product("후드티", "설명", initialStock, 50_000));

        List<long[]> pendingOrders = new ArrayList<>();
        for (int i = 0; i < pendingOrderCount; i++) {
            User user = userJpaRepository.save(new User("결제자" + i));
            long orderId = orderService.createOrder(user.getId(), List.of(new Item(hoodie.getId(), 1)));
            pendingOrders.add(new long[]{orderId, user.getId()});
        }
        List<Long> newOrderUserIds = new ArrayList<>();
        for (int i = 0; i < newOrderCount; i++) {
            newOrderUserIds.add(userJpaRepository.save(new User("신규" + i)).getId());
        }

        doAnswer(invocation -> {
            PaymentCommand command = invocation.getArgument(0);
            return command.orderId() % 2 == 0
                    ? PaymentResult.success("fake-tx-" + command.orderId())
                    : PaymentResult.failed("FAKE_DECLINED");
        }).when(fakePaymentClient).pay(any());

        long expectedPaidCount = pendingOrders.stream().filter(o -> o[0] % 2 == 0).count();
        long expectedFailedCount = pendingOrderCount - expectedPaidCount;

        List<Callable<?>> tasks = new ArrayList<>();
        for (long[] order : pendingOrders) {
            tasks.add(() -> paymentFacade.pay(order[0], order[1]));
        }
        for (long userId : newOrderUserIds) {
            tasks.add(() -> orderService.createOrder(userId, List.of(new Item(hoodie.getId(), 1))));
        }

        ConcurrentResult result = runConcurrently(tasks);

        Product found = findProduct(hoodie.getId());
        System.out.printf("결제 성공 %d건, 결제 실패 %d건, 신규 주문 %d건 → stock=%d, reserved=%d%n",
                expectedPaidCount, expectedFailedCount, newOrderCount, found.getStock(), found.getReservedStock());

        assertSoftly(softly -> {
            softly.assertThat(result.unexpectedErrors()).as("예외 없이 모두 처리").isEmpty();
            softly.assertThat(result.successCount()).isEqualTo(pendingOrderCount + newOrderCount);
            softly.assertThat(found.getStock())
                    .as("stock = 초기 재고 - 결제 성공 수량")
                    .isEqualTo(initialStock - (int) expectedPaidCount);
            softly.assertThat(found.getReservedStock())
                    .as("reserved = 아직 결제 전인 신규 주문 수량 (실패분은 해제, 성공분은 확정)")
                    .isEqualTo(newOrderCount);
        });
    }

    @Test
    void 여러_상품을_서로_반대_순서로_동시에_주문해도_데드락_없이_모두_예약된다() throws InterruptedException {
        int orderCountPerDirection = 50;
        Product hoodie = productJpaRepository.save(new Product("후드티", "설명", 1_000, 50_000));
        Product cap = productJpaRepository.save(new Product("모자", "설명", 1_000, 20_000));

        List<Callable<?>> tasks = new ArrayList<>();
        for (int i = 0; i < orderCountPerDirection; i++) {
            long userA = userJpaRepository.save(new User("정순" + i)).getId();
            long userB = userJpaRepository.save(new User("역순" + i)).getId();
            tasks.add(() -> orderService.createOrder(userA, List.of(
                    new Item(hoodie.getId(), 1), new Item(cap.getId(), 1))));
            tasks.add(() -> orderService.createOrder(userB, List.of(
                    new Item(cap.getId(), 1), new Item(hoodie.getId(), 1))));
        }

        ConcurrentResult result = runConcurrently(tasks);

        assertSoftly(softly -> {
            softly.assertThat(result.unexpectedErrors()).as("데드락/락 타임아웃 예외 없음").isEmpty();
            softly.assertThat(result.successCount()).isEqualTo(orderCountPerDirection * 2);
            softly.assertThat(findProduct(hoodie.getId()).getReservedStock()).isEqualTo(orderCountPerDirection * 2);
            softly.assertThat(findProduct(cap.getId()).getReservedStock()).isEqualTo(orderCountPerDirection * 2);
        });
    }

    private ConcurrentResult runConcurrently(List<Callable<?>> tasks) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(tasks.size());
        Queue<Object> successes = new ConcurrentLinkedQueue<>();
        Queue<Throwable> errors = new ConcurrentLinkedQueue<>();

        for (Callable<?> task : tasks) {
            executor.submit(() -> {
                try {
                    start.await();
                    Object value = task.call();
                    successes.add(value == null ? "ok" : value);
                } catch (Throwable t) {
                    errors.add(t);
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        boolean finished = done.await(60, TimeUnit.SECONDS);
        executor.shutdown();
        assertThat(finished).as("60초 안에 모든 작업이 끝나야 한다").isTrue();

        errors.stream()
                .map(t -> t.getClass().getSimpleName() + ": " + t.getMessage())
                .distinct()
                .forEach(message -> System.out.println("[동시성 테스트 예외] " + message));

        return new ConcurrentResult(List.copyOf(successes), List.copyOf(errors));
    }

    private OrderStatus findOrderStatus(long orderId) {
        return orderJpaRepository.findById(orderId).orElseThrow().getOrderStatus();
    }

    private Product findProduct(long productId) {
        return productJpaRepository.findById(productId).orElseThrow();
    }

    private record ConcurrentResult(List<Object> successes, List<Throwable> errors) {

        int successCount() {
            return successes.size();
        }

        long errorCount(OrderErrorCode errorCode) {
            return errors.stream()
                    .filter(e -> e instanceof BusinessException be && be.getErrorCode() == errorCode)
                    .count();
        }

        List<Throwable> unexpectedErrors() {
            return errors.stream()
                    .filter(e -> !(e instanceof BusinessException be && be.getErrorCode() == OrderErrorCode.INVALID_ORDER_STATUS))
                    .toList();
        }
    }
}
