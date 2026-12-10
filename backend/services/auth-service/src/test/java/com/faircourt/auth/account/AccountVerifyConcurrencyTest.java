package com.faircourt.auth.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Concurrency cap around password checks (Security baseline T13). No Spring context, no database. */
class AccountVerifyConcurrencyTest {

    /** Encoder whose matches() blocks until released, counting how many checks run at the same time. */
    private static final class BlockingEncoder implements PasswordEncoder {
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();
        final CountDownLatch release = new CountDownLatch(1);

        @Override
        public String encode(CharSequence raw) {
            return "hash";
        }

        @Override
        public boolean matches(CharSequence raw, String encoded) {
            int now = running.incrementAndGet();
            peak.accumulateAndGet(now, Math::max);
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                running.decrementAndGet();
            }
            return true;
        }
    }

    private static AccountVerifyService service(BlockingEncoder encoder, int max, Duration wait) {
        return new AccountVerifyService(null, encoder, new VerifyConcurrencyProperties(max, wait));
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
    }

    @Test
    void defaultsAreEightChecksAndTwoSecondsWait() {
        VerifyConcurrencyProperties defaults = new VerifyConcurrencyProperties(null, null);

        assertThat(defaults.maxConcurrent()).isEqualTo(8);
        assertThat(defaults.maxWait()).isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    void neverMoreChecksThanTheCapRunAtOnceAndTheRestAreRefusedAfterTheWait() throws Exception {
        BlockingEncoder encoder = new BlockingEncoder();
        AccountVerifyService service = service(encoder, 2, Duration.ofMillis(150));
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync(() -> service.matchesWithinCap("p", "h"));
        CompletableFuture<Boolean> second = CompletableFuture.supplyAsync(() -> service.matchesWithinCap("p", "h"));
        waitUntil(() -> encoder.running.get() == 2);

        assertThatThrownBy(() -> service.matchesWithinCap("p", "h"))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));

        assertThat(encoder.peak.get()).isEqualTo(2);
        encoder.release.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isTrue();
        assertThat(second.get(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void aWaitingCallerProceedsWhenASlotFrees() throws Exception {
        BlockingEncoder encoder = new BlockingEncoder();
        AccountVerifyService service = service(encoder, 1, Duration.ofSeconds(5));
        CompletableFuture<Boolean> holder = CompletableFuture.supplyAsync(() -> service.matchesWithinCap("p", "h"));
        waitUntil(() -> encoder.running.get() == 1);
        CompletableFuture<Boolean> waiter = CompletableFuture.supplyAsync(() -> service.matchesWithinCap("p", "h"));
        Thread.sleep(100);
        assertThat(waiter.isDone()).isFalse();

        encoder.release.countDown();

        assertThat(holder.get(5, TimeUnit.SECONDS)).isTrue();
        assertThat(waiter.get(5, TimeUnit.SECONDS)).isTrue();
        assertThat(encoder.peak.get()).isEqualTo(1);
    }

    @Test
    void aFreedSlotIsReusedAfterARefusal() throws Exception {
        BlockingEncoder encoder = new BlockingEncoder();
        encoder.release.countDown();
        AccountVerifyService service = service(encoder, 1, Duration.ofMillis(50));

        assertThat(service.matchesWithinCap("p", "h")).isTrue();
        assertThat(service.matchesWithinCap("p", "h")).isTrue();
    }
}
