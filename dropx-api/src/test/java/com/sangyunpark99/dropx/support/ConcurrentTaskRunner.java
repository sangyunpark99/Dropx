package com.sangyunpark99.dropx.support;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.exception.ErrorCode;

import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ConcurrentTaskRunner {

    private static final Duration TERMINATION_TIMEOUT = Duration.ofSeconds(30);

    private final int threadPoolSize;
    private final Duration timeout;
    private boolean terminated = true;

    public ConcurrentTaskRunner(int threadPoolSize, Duration timeout) {
        this.threadPoolSize = threadPoolSize;
        this.timeout = timeout;
    }

    public Result run(List<? extends Callable<?>> tasks) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(threadPoolSize);
        terminated = false;

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(tasks.size());
        Queue<Object> successes = new ConcurrentLinkedQueue<>();
        Queue<Throwable> errors = new ConcurrentLinkedQueue<>();

        try {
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
            if (!done.await(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new AssertionError("%d초 안에 끝나지 않은 작업이 %d개 남았습니다."
                        .formatted(timeout.toSeconds(), done.getCount()));
            }
        } finally {
            terminated = shutdownAndAwaitTermination(executor);
        }

        if (!terminated) {
            throw new IllegalStateException("executor 가 %d초 안에 종료되지 않았습니다."
                    .formatted(TERMINATION_TIMEOUT.toSeconds()));
        }

        errors.stream()
                .map(t -> t.getClass().getSimpleName() + ": " + t.getMessage())
                .distinct()
                .forEach(message -> System.out.println("[동시성 테스트 예외] " + message));

        return new Result(List.copyOf(successes), List.copyOf(errors));
    }

    public boolean isTerminated() {
        return terminated;
    }

    private static boolean shutdownAndAwaitTermination(ExecutorService executor) {
        executor.shutdownNow();

        boolean interrupted = Thread.interrupted();
        long deadline = System.nanoTime() + TERMINATION_TIMEOUT.toNanos();
        try {
            while (true) {
                try {
                    long remaining = deadline - System.nanoTime();
                    return executor.awaitTermination(Math.max(remaining, 0), TimeUnit.NANOSECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public record Result(List<Object> successes, List<Throwable> errors) {

        public int successCount() {
            return successes.size();
        }

        public long countErrors(ErrorCode errorCode) {
            return errors.stream()
                    .filter(e -> e instanceof BusinessException be && be.getErrorCode() == errorCode)
                    .count();
        }

        public List<Throwable> errorsExcept(ErrorCode... expected) {
            Set<ErrorCode> expectedCodes = Set.of(expected);
            return errors.stream()
                    .filter(e -> !(e instanceof BusinessException be && expectedCodes.contains(be.getErrorCode())))
                    .toList();
        }
    }
}
