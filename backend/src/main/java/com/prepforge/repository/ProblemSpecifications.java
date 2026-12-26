package com.prepforge.repository;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemStatus;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds PostgreSQL-safe dynamic JPA Specifications for user-scoped problem filtering.
 * Predicates are added only when a filter is non-null/non-blank, avoiding untyped NULL parameters.
 */
public final class ProblemSpecifications {

    private ProblemSpecifications() {
    }

    public static Specification<Problem> forUserWithFilters(
            Long userId,
            ProblemStatus status,
            Difficulty difficulty,
            String topic,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (difficulty != null) {
                predicates.add(cb.equal(root.get("difficulty"), difficulty));
            }
            if (topic != null && !topic.isBlank()) {
                String normalizedTopic = topic.trim().toLowerCase(Locale.ROOT);
                Subquery<Long> topicSubquery = query.subquery(Long.class);
                Root<Problem> subRoot = topicSubquery.from(Problem.class);
                Join<Problem, String> topicJoin = subRoot.join("topics");
                topicSubquery.select(subRoot.get("id"))
                        .where(
                                cb.equal(subRoot.get("id"), root.get("id")),
                                cb.equal(cb.lower(topicJoin), normalizedTopic)
                        );
                predicates.add(cb.exists(topicSubquery));
            }
            if (search != null && !search.isBlank()) {
                String trimmedSearch = search.trim();
                String pattern = "%" + escapeLike(trimmedSearch.toLowerCase(Locale.ROOT)) + "%";
                Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern, '\\');

                Integer parsedNumber = tryParsePositiveInt(trimmedSearch);
                if (parsedNumber != null) {
                    predicates.add(cb.or(titleMatch, cb.equal(root.get("leetcodeNumber"), parsedNumber)));
                } else {
                    predicates.add(titleMatch);
                }
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static Integer tryParsePositiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
