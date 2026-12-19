package com.scaleflow.shipment.client;

import com.scaleflow.common.api.ApiResponse;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.shipment.exception.DownstreamServiceException;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class RestClientSupplierClient implements SupplierClient {

    private final RestClient restClient;

    public RestClientSupplierClient(
            @Value("${scaleflow.supplier.base-url:http://localhost:8085}") String baseUrl,
            @Value("${scaleflow.client.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${scaleflow.client.read-timeout-ms:4000}") long readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public PurchaseOrderSummary getPurchaseOrder(UUID purchaseOrderId, String bearerToken) {
        try {
            ApiResponse<PurchaseOrderSummary> body = com.scaleflow.common.resilience.IdempotentRetryExecutor.execute(
                    "supplier.getPurchaseOrder", 2, 150L,
                    () -> restClient.get()
                            .uri("/api/v1/purchase-orders/{id}", purchaseOrderId)
                            .headers(h -> applyHeaders(h, bearerToken))
                            .retrieve()
                            .body(new ParameterizedTypeReference<>() {})
            );
            if (body == null || !body.success() || body.data() == null) {
                throw new DownstreamServiceException("Invalid response from Supplier Service", HttpStatus.BAD_GATEWAY);
            }
            return body.data();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Purchase order not found: " + purchaseOrderId);
        } catch (HttpClientErrorException ex) {
            throw new DownstreamServiceException("Supplier Service rejected PO lookup (" + ex.getStatusCode().value() + ")", HttpStatus.valueOf(ex.getStatusCode().value()));
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new DownstreamServiceException("Supplier Service unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @Override
    public void receiveItems(UUID purchaseOrderId, List<ReceiveLine> items, String notes, String bearerToken) {
        try {
            restClient.post()
                    .uri("/api/v1/purchase-orders/{id}/receive", purchaseOrderId)
                    .headers(h -> applyHeaders(h, bearerToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("items", items, "notes", notes != null ? notes : "Inbound shipment received"))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException ex) {
            throw new DownstreamServiceException("Supplier Service rejected PO receipt (" + ex.getStatusCode().value() + ")", HttpStatus.valueOf(ex.getStatusCode().value()));
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            throw new DownstreamServiceException("Supplier Service unavailable during PO receipt", HttpStatus.SERVICE_UNAVAILABLE);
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
