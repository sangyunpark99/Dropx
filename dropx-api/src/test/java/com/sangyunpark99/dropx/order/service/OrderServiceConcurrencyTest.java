package com.sangyunpark99.dropx.order.service;

import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.exception.ProductErrorCode;
import com.sangyunpark99.dropx.product.repository.ProductJpaRepository;
import com.sangyunpark99.dropx.support.ConcurrentTaskRunner;
import com.sangyunpark99.dropx.user.domain.User;
import com.sangyunpark99.dropx.user.repository.UserJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest.Item;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

@SpringBootTest
class OrderServiceConcurrencyTest {

    private static final int STOCK = 10;
    private static final int USER_COUNT = 100;
    private static final int THREAD_POOL_SIZE = 32;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserJpaRepository userJpaRepository;

    @Autowired
    private ProductJpaRepository productJpaRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ConcurrentTaskRunner runner = new ConcurrentTaskRunner(THREAD_POOL_SIZE, Duration.ofSeconds(60));

    private Product product;
    private final List<Long> userIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        product = productJpaRepository.save(new Product("한정판 후드티", "설명", STOCK, 50_000));
        for (int i = 0; i < USER_COUNT; i++) {
            userIds.add(userJpaRepository.save(new User("user" + i)).getId());
        }
    }

    @AfterEach
    void tearDown() {
        if (!runner.isTerminated()) {
            throw new IllegalStateException("동시성 작업이 아직 실행 중이라 DB 정리를 하지 않습니다.");
        }
        jdbcTemplate.update("delete from order_item");
        jdbcTemplate.update("delete from orders");
        jdbcTemplate.update("delete from products");
        jdbcTemplate.update("delete from users");
    }

    @Test
    void 재고_10개_상품에_100명이_동시에_1개씩_주문하면_10명만_성공한다() throws InterruptedException {
        List<Callable<Long>> tasks = new ArrayList<>();
        for (long userId : userIds) {
            tasks.add(() -> orderService.createOrder(userId, List.of(new Item(product.getId(), 1))));
        }

        ConcurrentTaskRunner.Result result = runner.run(tasks);

        Product found = productJpaRepository.findById(product.getId()).orElseThrow();
        Long orderedQuantity = jdbcTemplate.queryForObject(
                "select coalesce(sum(quantity), 0) from order_item where product_id = ?",
                Long.class, product.getId());

        assertSoftly(softly -> {
            softly.assertThat(result.errorsExcept(ProductErrorCode.OUT_OF_STOCK)).as("OUT_OF_STOCK 외의 예외").isEmpty();
            softly.assertThat(result.successCount()).as("성공한 주문 수").isEqualTo(STOCK);
            softly.assertThat(result.countErrors(ProductErrorCode.OUT_OF_STOCK)).as("재고 부족으로 실패한 주문 수").isEqualTo(USER_COUNT - STOCK);
            softly.assertThat(orderedQuantity).as("order_item 에 기록된 수량 합").isEqualTo(STOCK);
            softly.assertThat(found.getReservedStock()).as("DB 의 예약 재고").isEqualTo(STOCK);
            softly.assertThat(found.getAvailableStock()).as("DB 의 가용 재고").isZero();
        });
    }
}
