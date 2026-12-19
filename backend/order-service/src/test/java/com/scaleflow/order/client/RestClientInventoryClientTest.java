package com.scaleflow.order.client;

import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.order.client.InventoryClientDtos.ProductSnapshot;
import com.scaleflow.order.client.InventoryClientDtos.ReserveStockPayload;
import com.scaleflow.order.exception.InventoryReservationException;
import com.scaleflow.order.exception.InventoryUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class RestClientInventoryClientTest {

    private RestClientInventoryClient client;
    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8082");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new RestClientInventoryClient("http://localhost:8082", 2000, 3000);
        ReflectionTestUtils.setField(client, "restClient", builder.build());
    }

    @Test
    void getProduct_parsesApiResponseAndForwardsBearerToken() {
        UUID prodId = UUID.randomUUID();
        String json = """
                {"success":true,"data":{"id":"%s","sku":"SKU-9","name":"Bolt","unitPrice":12.50,"active":true}}
                """.formatted(prodId);

        mockServer.expect(requestTo("http://localhost:8082/api/v1/products/" + prodId))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer my-jwt"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        ProductSnapshot snapshot = client.getProduct(prodId, "my-jwt");

        assertThat(snapshot.sku()).isEqualTo("SKU-9");
        assertThat(snapshot.unitPrice()).isEqualByComparingTo("12.50");
        mockServer.verify();
    }

    @Test
    void getProduct_404MapsToResourceNotFound() {
        UUID prodId = UUID.randomUUID();
        mockServer.expect(requestTo("http://localhost:8082/api/v1/products/" + prodId))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.getProduct(prodId, "my-jwt"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reserveStock_409MapsToInventoryReservationException() {
        var payload = new ReserveStockPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 5, 15);
        mockServer.expect(requestTo("http://localhost:8082/api/v1/inventory/reservations"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        assertThatThrownBy(() -> client.reserveStock(payload, "my-jwt"))
                .isInstanceOf(InventoryReservationException.class);
    }

    @Test
    void releaseReservation_503MapsToInventoryUnavailableException() {
        UUID resId = UUID.randomUUID();
        mockServer.expect(org.springframework.test.web.client.ExpectedCount.twice(),
                        requestTo("http://localhost:8082/api/v1/inventory/reservations/" + resId + "/release"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServiceUnavailable());

        assertThatThrownBy(() -> client.releaseReservation(resId, "my-jwt"))
                .isInstanceOf(InventoryUnavailableException.class);
        mockServer.verify();
    }
}
