package ua.nure.neurorobot.scores.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.nure.neurorobot.auth.config.NrAuthenticationToken;
import ua.nure.neurorobot.auth.config.SecurityConfig;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.participants.dto.AvatarDto;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.service.ScreenLeaderboardService;

/** Row T25: the leaderboard route on the real security chain with the service mocked. */
@WebMvcTest(controllers = LeaderboardController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class LeaderboardControllerTest {

    private final UUID sessionId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ScreenLeaderboardService service;

    @Test
    @DisplayName("T25 a screen principal gets 200 with the property `final` (not `finalTable`) and the service receives that principal; no cookie gets 401 problem JSON")
    void getLeaderboard_screenPrincipal_200_noPrincipal_401() throws Exception {
        // red when the controller passes null as the caller: the mock answers null and the body is empty
        ScreenPrincipal principal = new ScreenPrincipal(sessionId);
        UUID pupil = UUID.randomUUID();
        LeaderboardView view = new LeaderboardView(sessionId, 12L, true, false, 3, Instant.parse("2026-12-14T12:00:00Z"),
                List.of(new LeaderboardRowDto(1, pupil, "Ann", "Bolt", new AvatarDto("SKY", "ROUND", "NONE"), 3, 2,
                        new BigDecimal("77.500"), List.of())),
                List.of(), List.of());
        when(service.getLeaderboard(principal, sessionId)).thenReturn(view);

        mvc.perform(get("/api/v1/screen/" + sessionId + "/leaderboard").with(authentication(new NrAuthenticationToken(principal))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.final").value(true))
                .andExpect(jsonPath("$.finalTable").doesNotExist())
                .andExpect(jsonPath("$.preliminary").value(false))
                .andExpect(jsonPath("$.version").value(12))
                .andExpect(jsonPath("$.stage").value(3))
                .andExpect(jsonPath("$.overall[0].alias").value("Ann"))
                .andExpect(jsonPath("$.overall[0].overallScore").value(77.5));

        mvc.perform(get("/api/v1/screen/" + sessionId + "/leaderboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
