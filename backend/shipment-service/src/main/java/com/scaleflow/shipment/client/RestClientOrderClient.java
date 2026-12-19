package com.scaleflow.shipment.client;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.shipment.exception.DownstreamServiceException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

@Component
public class RestClientOrderClient implements OrderClient {

    private final RestClient restClient;

    public RestClientOrderClient(
            @Value("${scaleflow.order.base-url:http://localhost:8083}") String baseUrl,
            @Value("${scaleflow.client.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${scaleflow.client.read-timeout-ms:4000}") long readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public OrderSummary getOrder(UUID orderId, String bearerToken) {
        try {
            ApiResponse<OrderSummary> body = com.scaleflow.common.resilience.IdempotentRetryExecutor.execute(
                    "order.getOrder", 2, 150L,
                    () -> restClient.get()
                            .uri("/api/v1/orders/{id}", orderId)
                            .headers(h -> applyHeaders(h, bearerToken))
                            .retrieve()
                            .body(new ParameterizedTypeReference<>() {})
            );
            if (body == null || !body.success() || body.data() == null) {
                throw new DownstreamServiceException("Invalid response from Order Service", HttpStatus.BAD_GATEWAY);
            }
            return body.data();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Order not found in Order Service: " + orderId);
        } catch (HttpClientErrorException ex) {
            throw new DownstreamServiceException("Order Service rejected lookup (" + ex.getStatusCode().value() + ")", HttpStatus.valueOf(ex.getStatusCode().value()));
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new DownstreamServiceException("Order Service unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void applyHeaders(HttpHeaders headers, String bearerToken) {
        if (bearerToken != null && !bearerToken.isBlank()) {
            headers.setBearerAuth(bearerToken);
        }
        String correlationId = MDC.get("correlationId");
        if (correlationId != null && !correlationId.isBlank()) {
            headers.set("X-Correlation-Id", correlationId);
        }
    }
}
