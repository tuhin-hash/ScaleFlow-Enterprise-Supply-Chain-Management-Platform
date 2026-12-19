package com.scaleflow.order.client;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.order.client.InventoryClientDtos.ProductSnapshot;
import com.scaleflow.order.client.InventoryClientDtos.ReservationResult;
import com.scaleflow.order.client.InventoryClientDtos.ReserveStockPayload;
import com.scaleflow.order.exception.InventoryReservationException;
import com.scaleflow.order.exception.InventoryUnavailableException;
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
public class RestClientInventoryClient implements InventoryClient {

    private final RestClient restClient;

    public RestClientInventoryClient(
            @Value("${scaleflow.inventory.base-url}") String baseUrl,
            @Value("${scaleflow.inventory.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${scaleflow.inventory.read-timeout-ms:3000}") long readTimeoutMs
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
    public ProductSnapshot getProduct(UUID productId, String bearerToken) {
        try {
            ApiResponse<ProductSnapshot> body = com.scaleflow.common.resilience.IdempotentRetryExecutor.execute(
                    "inventory.getProduct", 2, 150L,
                    () -> restClient.get()
                            .uri("/api/v1/products/{id}", productId)
                            .headers(h -> applyHeaders(h, bearerToken))
                            .retrieve()
                            .body(new ParameterizedTypeReference<>() {})
            );

            if (body == null || !body.success() || body.data() == null) {
                throw new InventoryUnavailableException("Invalid response from Inventory Service when fetching product " + productId);
            }
            return body.data();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Product not found in Inventory Service: " + productId);
        } catch (HttpClientErrorException ex) {
            throw new InventoryReservationException(
                    "Inventory Service rejected product lookup (" + ex.getStatusCode().value() + ")",
                    HttpStatus.valueOf(ex.getStatusCode().value())
            );
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new InventoryUnavailableException("Inventory Service unavailable during product lookup");
        }
    }

    @Override
    public ReservationResult reserveStock(ReserveStockPayload payload, String bearerToken) {
        try {
            ApiResponse<ReservationResult> body = restClient.post()
                    .uri("/api/v1/inventory/reservations")
                    .headers(h -> applyHeaders(h, bearerToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (body == null || !body.success() || body.data() == null) {
                throw new InventoryUnavailableException("Invalid response from Inventory Service during stock reservation");
            }
            return body.data();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new InventoryReservationException("Inventory record not found for product " + payload.productId(), HttpStatus.NOT_FOUND);
        } catch (HttpClientErrorException.Conflict ex) {
            throw new InventoryReservationException("Insufficient stock or conflict for product " + payload.productId(), HttpStatus.CONFLICT);
        } catch (HttpClientErrorException ex) {
            throw new InventoryReservationException(
                    "Inventory reservation rejected (" + ex.getStatusCode().value() + ")",
                    HttpStatus.valueOf(ex.getStatusCode().value())
            );
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new InventoryUnavailableException("Inventory Service unavailable during stock reservation");
        }
    }

    @Override
    public void releaseReservation(UUID reservationId, String bearerToken) {
        try {
            com.scaleflow.common.resilience.IdempotentRetryExecutor.execute(
                    "inventory.releaseReservation", 2, 150L,
                    () -> restClient.post()
                            .uri("/api/v1/inventory/reservations/{id}/release", reservationId)
                            .headers(h -> applyHeaders(h, bearerToken))
                            .retrieve()
                            .toBodilessEntity()
            );
        } catch (HttpClientErrorException ex) {
            throw new InventoryReservationException(
                    "Failed to release reservation " + reservationId + " (" + ex.getStatusCode().value() + ")",
                    HttpStatus.valueOf(ex.getStatusCode().value())
            );
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new InventoryUnavailableException("Inventory Service unavailable during reservation release");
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
