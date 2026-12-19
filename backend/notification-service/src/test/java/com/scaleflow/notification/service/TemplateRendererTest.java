package com.scaleflow.notification.service;

import com.scaleflow.notification.exception.InvalidTemplateException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateRendererTest {

    private final TemplateRenderer renderer = new TemplateRenderer();

    @Test
    void rendersLiteralVariablesSafely() {
        String rendered = renderer.render(
                "Order {{orderNumber}} confirmed for {{amount}}",
                Map.of("orderNumber", "ORD-1001", "amount", "$49.99")
        );
        assertThat(rendered).isEqualTo("Order ORD-1001 confirmed for $49.99");
    }

    @Test
    void throwsOnMissingRequiredVariable() {
        assertThatThrownBy(() -> renderer.render("Order {{orderNumber}} for {{customerName}}", Map.of("orderNumber", "ORD-1")))
                .isInstanceOf(InvalidTemplateException.class)
                .hasMessageContaining("customerName");
    }

    @Test
    void rejectsMalformedPlaceholderSyntax() {
        assertThatThrownBy(() -> renderer.validateSyntax("Hello {{unclosed"))
                .isInstanceOf(InvalidTemplateException.class);
        assertThatThrownBy(() -> renderer.validateSyntax("Hello {{bad expr}}"))
                .isInstanceOf(InvalidTemplateException.class);
    }
}
