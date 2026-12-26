package com.prepforge.dto;

/**
 * Response returned by {@code POST /api/sync/problems}.
 */
public record SyncProblemResponse(
        ProblemResponse problem,
        SolutionResponse solution,
        String problemAction,
        String solutionAction
) {
}
