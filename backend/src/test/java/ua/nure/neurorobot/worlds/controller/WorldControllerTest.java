package ua.nure.neurorobot.worlds.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldListResponse;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldCatalogService;

/** {@code GET /api/v1/admin/worlds} on the real security chain with the service mocked. */
@WebMvcTest(controllers = WorldController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class WorldControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private WorldCatalogService worldCatalogService;

    @Test
    @DisplayName("T57 GET /api/v1/admin/worlds as admin answers 200 with items[0].worldKey robotics and two levels")
    void listWorlds_asAdmin_returnsTheCatalog() throws Exception {
        WorldSummaryDto robotics = new WorldSummaryDto("robotics", "1.0.0", "Robotics",
                "A robot finds its way across a map to the finish, avoiding walls and danger zones.",
                WorldType.GRID_NAVIGATION,
                List.of(new WorldLevelSummaryDto(1, "Architect"), new WorldLevelSummaryDto(2, "Trainer")));
        when(worldCatalogService.listWorlds()).thenReturn(new WorldListResponse(List.of(robotics)));

        mvc.perform(get("/api/v1/admin/worlds")
                        .with(authentication(new NrAuthenticationToken(new AdminPrincipal(UUID.randomUUID(), "teacher")))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].worldKey").value("robotics"))
                .andExpect(jsonPath("$.items[0].worldVersion").value("1.0.0"))
                .andExpect(jsonPath("$.items[0].type").value("GRID_NAVIGATION"))
                .andExpect(jsonPath("$.items[0].levels.length()").value(2))
                .andExpect(jsonPath("$.items[0].levels[1].name").value("Trainer"));
        // red when the controller does not return the service's list (an empty items array)
    }
}
