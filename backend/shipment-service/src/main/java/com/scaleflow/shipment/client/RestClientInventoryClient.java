package com.scaleflow.shipment.client;

import com.scaleflow.shipment.exception.DownstreamServiceException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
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
import java.util.Map;
import java.util.UUID;

@Component
public class RestClientInventoryClient implements InventoryClient {

    private final RestClient restClient;

    public RestClientInventoryClient(
            @Value("${scaleflow.inventory.base-url:http://localhost:8082}") String baseUrl,
            @Value("${scaleflow.client.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${scaleflow.client.read-timeout-ms:4000}") long readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public void adjustStock(UUID productId, UUID warehouseId, int delta, String bearerToken) {
        try {
            restClient.post()
                    .uri("/api/v1/inventory/adjust")
                    .headers(h -> applyHeaders(h, bearerToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("productId", productId, "warehouseId", warehouseId, "delta", delta))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException ex) {
            throw new DownstreamServiceException("Inventory Service rejected stock adjustment (" + ex.getStatusCode().value() + ")", HttpStatus.valueOf(ex.getStatusCode().value()));
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new DownstreamServiceException("Inventory Service unavailable during stock adjustment", HttpStatus.SERVICE_UNAVAILABLE);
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
