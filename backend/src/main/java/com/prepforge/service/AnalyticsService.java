package com.prepforge.service;

import com.prepforge.dto.AnalyticsOverviewResponse;
import com.prepforge.entity.User;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.repository.AnalyticsRepository;
import com.prepforge.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service providing user-scoped SQL analytics summaries.
 */
@Service
public class AnalyticsService {

    private final AnalyticsRepository analyticsRepository;
    private final UserRepository userRepository;

    public AnalyticsService(AnalyticsRepository analyticsRepository, UserRepository userRepository) {
        this.analyticsRepository = analyticsRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(String userEmail) {
        String normalizedEmail = userEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);
        return analyticsRepository.fetchOverview(user.getId());
    }
}
