package com.scaleflow.order.client;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.order.client.PaymentClientDtos.PaymentResult;
import com.scaleflow.order.client.PaymentClientDtos.ProcessPaymentPayload;
import com.scaleflow.order.client.PaymentClientDtos.RefundPaymentPayload;
import com.scaleflow.order.client.PaymentClientDtos.RefundResult;
import com.scaleflow.order.exception.PaymentProcessingException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

@Component
public class RestClientPaymentClient implements PaymentClient {

    private final RestClient restClient;

    public RestClientPaymentClient(
            @Value("${scaleflow.payment.base-url:http://localhost:8084}") String baseUrl,
            @Value("${scaleflow.payment.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${scaleflow.payment.read-timeout-ms:4000}") long readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public PaymentResult processPayment(ProcessPaymentPayload payload, String idempotencyKey, String bearerToken) {
        try {
            ApiResponse<PaymentResult> body = restClient.post()
                    .uri("/api/v1/payments")
                    .headers(h -> applyHeaders(h, idempotencyKey, bearerToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (body == null || !body.success() || body.data() == null) {
                throw new PaymentProcessingException("Invalid response from Payment Service", HttpStatus.BAD_GATEWAY);
            }
            return body.data();
        } catch (HttpClientErrorException ex) {
            throw new PaymentProcessingException(
                    "Payment rejected (" + ex.getStatusCode().value() + ")",
                    HttpStatus.valueOf(ex.getStatusCode().value())
            );
        } catch (HttpServerErrorException.GatewayTimeout | ResourceAccessException ex) {
            throw new PaymentProcessingException("Payment Service timed out or is unreachable", HttpStatus.GATEWAY_TIMEOUT);
        } catch (HttpServerErrorException ex) {
            throw new PaymentProcessingException("Payment Service error (" + ex.getStatusCode().value() + ")", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @Override
    public RefundResult refundPayment(UUID paymentId, RefundPaymentPayload payload, String idempotencyKey, String bearerToken) {
        try {
            ApiResponse<RefundResult> body = restClient.post()
                    .uri("/api/v1/payments/{id}/refund", paymentId)
                    .headers(h -> applyHeaders(h, idempotencyKey, bearerToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (body == null || !body.success() || body.data() == null) {
                throw new PaymentProcessingException("Invalid refund response from Payment Service", HttpStatus.BAD_GATEWAY);
            }
            return body.data();
        } catch (HttpClientErrorException ex) {
            throw new PaymentProcessingException(
                    "Refund rejected (" + ex.getStatusCode().value() + ")",
                    HttpStatus.valueOf(ex.getStatusCode().value())
            );
        } catch (HttpServerErrorException.GatewayTimeout | ResourceAccessException ex) {
            throw new PaymentProcessingException("Payment Service timed out during refund", HttpStatus.GATEWAY_TIMEOUT);
        } catch (HttpServerErrorException ex) {
            throw new PaymentProcessingException("Payment Service error during refund", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void applyHeaders(HttpHeaders headers, String idempotencyKey, String bearerToken) {
        if (bearerToken != null && !bearerToken.isBlank()) {
            headers.setBearerAuth(bearerToken);
        }
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        String correlationId = MDC.get("correlationId");
        if (correlationId != null && !correlationId.isBlank()) {
            headers.set("X-Correlation-Id", correlationId);
        }
    }
}
