package com.scaleflow.common.resilience;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.function.Supplier;

/**
 * Bounded retry helper strictly for IDEMPOTENT HTTP operations (GET reads, idempotent releases).
 * Never wrap non-idempotent mutations (e.g., stock deductions without idempotency keys).
 */
public final class IdempotentRetryExecutor {

    private static final Logger log = LoggerFactory.getLogger(IdempotentRetryExecutor.class);

    private IdempotentRetryExecutor() {
    }

    public static <T> T execute(String operationName, int maxAttempts, long backoffMs, Supplier<T> action) {
        int attempts = Math.max(1, maxAttempts);
        RuntimeException lastEx = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return action.get();
            } catch (ResourceAccessException
                     | HttpServerErrorException.ServiceUnavailable
                     | HttpServerErrorException.GatewayTimeout ex) {
                lastEx = ex;
                if (attempt == attempts) {
                    throw ex;
                }
                log.warn("[IdempotentRetry] Transient failure on {} (attempt {}/{}); retrying in {}ms",
                        operationName, attempt, attempts, backoffMs);
                sleepQuietly(backoffMs * attempt);
            }
        }
        throw lastEx != null ? lastEx : new IllegalStateException("Retry loop terminated unexpectedly");
    }

    private static void sleepQuietly(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during retry backoff", ie);
        }
    }
}
