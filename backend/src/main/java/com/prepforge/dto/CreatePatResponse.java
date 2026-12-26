package com.prepforge.dto;

/**
 * Returned ONCE upon PAT creation with the raw {@code pf_pat_...} token and safe metadata.
 */
public record CreatePatResponse(
        String token,
        PatResponse pat
) {
}
