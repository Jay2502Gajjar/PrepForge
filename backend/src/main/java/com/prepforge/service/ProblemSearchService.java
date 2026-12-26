package com.prepforge.service;

import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ProblemSearchResultResponse;
import com.prepforge.entity.User;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.repository.ProblemSearchRepository;
import com.prepforge.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service exposing weighted PostgreSQL full-text search over a user's problems, topics, and solutions.
 */
@Service
public class ProblemSearchService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ProblemSearchRepository problemSearchRepository;
    private final UserRepository userRepository;

    public ProblemSearchService(
            ProblemSearchRepository problemSearchRepository,
            UserRepository userRepository
    ) {
        this.problemSearchRepository = problemSearchRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProblemSearchResultResponse> search(String userEmail, String query, int page, int size) {
        String normalizedEmail = userEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);

        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        return problemSearchRepository.search(user.getId(), query.trim(), safePage, safeSize);
    }
}
