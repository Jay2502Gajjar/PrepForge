package com.prepforge.service;

import com.prepforge.dto.AnalyticsOverviewResponse;
import com.prepforge.dto.TopicWeaknessResponse;
import com.prepforge.entity.User;
import com.prepforge.repository.AnalyticsRepository;
import com.prepforge.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private AnalyticsRepository analyticsRepository;

    @Mock
    private UserRepository userRepository;

    @Test
    void getOverviewResolvesNormalizedUserAndDelegatesToRepository() {
        User alice = new User("alice", "alice@example.com", "hashed");
        ReflectionTestUtils.setField(alice, "id", 10L);
        AnalyticsOverviewResponse expected = new AnalyticsOverviewResponse(
                5, 3, 1, 1, 2, 4, 10, 80.0,
                List.of(new TopicWeaknessResponse("DP", 2, 4, 2.25, 1))
        );

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(analyticsRepository.fetchOverview(10L)).thenReturn(expected);

        AnalyticsService service = new AnalyticsService(analyticsRepository, userRepository);
        AnalyticsOverviewResponse actual = service.getOverview("  Alice@Example.com  ");

        assertThat(actual).isEqualTo(expected);
    }
}
