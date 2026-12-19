package com.scaleflow.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Ensures every incoming HTTP request has a validated correlationId and per-hop requestId
 * in SLF4J MDC and response headers, preventing CRLF log injection.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_KEY = "correlationId";
    public static final String REQUEST_ID_MDC_KEY = "requestId";

    private static final Pattern SAFE_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{1,64}$");

    public static String sanitizeOrGenerate(String raw) {
        if (raw == null || raw.isBlank() || !SAFE_ID_PATTERN.matcher(raw.trim()).matches()) {
            return UUID.randomUUID().toString();
        }
        return raw.trim();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String correlationId = sanitizeOrGenerate(request.getHeader(CORRELATION_HEADER));
        String requestId = UUID.randomUUID().toString();
        MDC.put(MDC_KEY, correlationId);
        MDC.put(REQUEST_ID_MDC_KEY, requestId);
        response.setHeader(CORRELATION_HEADER, correlationId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
            MDC.remove(REQUEST_ID_MDC_KEY);
        }
    }
}
