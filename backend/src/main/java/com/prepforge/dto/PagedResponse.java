package com.prepforge.dto;

import java.util.List;

/**
 * Stable pagination envelope avoiding direct serialization of Spring Data's {@code PageImpl}.
 */
public record PagedResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
