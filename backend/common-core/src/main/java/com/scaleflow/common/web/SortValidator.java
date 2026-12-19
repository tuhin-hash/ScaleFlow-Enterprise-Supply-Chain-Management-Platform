package com.scaleflow.common.web;

import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Validates client-supplied sortBy fields against strict per-endpoint allowlists
 * to prevent PropertyReferenceException (500) and entity property probing.
 */
public final class SortValidator {

    private SortValidator() {
    }

    public static Sort buildSort(String sortBy, String sortDir, Set<String> allowedFields, String defaultField) {
        String field = (sortBy == null || sortBy.isBlank()) ? defaultField : sortBy.trim();
        if (!allowedFields.contains(field)) {
            throw new IllegalArgumentException(
                    "Invalid sortBy field '" + field + "'. Allowed fields: " + allowedFields
            );
        }
        return "asc".equalsIgnoreCase(sortDir) ? Sort.by(field).ascending() : Sort.by(field).descending();
    }
}
