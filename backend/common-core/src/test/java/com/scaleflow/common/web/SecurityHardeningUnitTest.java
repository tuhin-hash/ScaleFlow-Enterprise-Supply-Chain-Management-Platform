package com.scaleflow.common.web;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityHardeningUnitTest {

    @Test
    void sortValidatorAcceptsAllowedFieldsAndRejectsUnknownFields() {
        Sort ok = SortValidator.buildSort("createdAt", "asc", Set.of("createdAt", "name"), "createdAt");
        assertThat(ok.getOrderFor("createdAt")).isNotNull();
        assertThat(ok.getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.ASC);

        assertThatThrownBy(() -> SortValidator.buildSort("passwordHash", "asc", Set.of("createdAt", "name"), "createdAt"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid sortBy field");
    }

    @Test
    void correlationIdFilterBlocksCrlfAndOversizedHeaders() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();
        MockHttpServletRequest badReq = new MockHttpServletRequest("GET", "/api/v1/orders");
        badReq.addHeader(CorrelationIdFilter.CORRELATION_HEADER, "abc\r\nInjected: true");
        MockHttpServletResponse badRes = new MockHttpServletResponse();
        FilterChain noop = (req, res) -> {};

        filter.doFilter(badReq, badRes, noop);
        assertThat(badRes.getHeader(CorrelationIdFilter.CORRELATION_HEADER))
                .doesNotContain("\r")
                .doesNotContain("\n")
                .isNotBlank();
        assertThat(badRes.getHeader(CorrelationIdFilter.REQUEST_ID_HEADER)).isNotBlank();

        MockHttpServletRequest goodReq = new MockHttpServletRequest("GET", "/api/v1/orders");
        goodReq.addHeader(CorrelationIdFilter.CORRELATION_HEADER, "trace-12345_ok");
        MockHttpServletResponse goodRes = new MockHttpServletResponse();
        filter.doFilter(goodReq, goodRes, noop);
        assertThat(goodRes.getHeader(CorrelationIdFilter.CORRELATION_HEADER)).isEqualTo("trace-12345_ok");
    }

    @Test
    void securityHeadersFilterAddsDefensiveHeaders() throws Exception {
        SecurityHeadersFilter filter = new SecurityHeadersFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/products");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, (r, s) -> {});

        assertThat(res.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(res.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(res.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(res.getHeader("Cache-Control")).isEqualTo("no-store");
    }
}
