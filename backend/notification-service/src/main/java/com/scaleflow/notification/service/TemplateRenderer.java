package com.scaleflow.notification.service;

import com.scaleflow.notification.exception.InvalidTemplateException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Safe literal variable substitution for {{variable}} placeholders.
 * Never evaluates code, SpEL, or scripting expressions.
 */
@Component
public class TemplateRenderer {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([a-zA-Z0-9_.-]+)\\}\\}");

    public void validateSyntax(String template) {
        if (template == null || template.isBlank()) {
            throw new InvalidTemplateException("Template content must not be blank");
        }
        String stripped = PLACEHOLDER_PATTERN.matcher(template).replaceAll("");
        if (stripped.contains("{{") || stripped.contains("}}")) {
            throw new InvalidTemplateException("Malformed template placeholder syntax");
        }
    }

    public String render(String template, Map<String, String> variables) {
        validateSyntax(template);
        Map<String, String> safeVars = variables != null ? variables : Map.of();

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = safeVars.get(key);
            if (value == null || value.isBlank()) {
                throw new InvalidTemplateException("Missing required template variable: " + key);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
