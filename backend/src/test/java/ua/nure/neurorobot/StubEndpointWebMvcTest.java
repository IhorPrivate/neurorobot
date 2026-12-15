package ua.nure.neurorobot;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.nure.neurorobot.auth.config.SecurityConfig;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.participants.controller.ParticipantController;
import ua.nure.neurorobot.participants.dto.JoinRequest;
import ua.nure.neurorobot.participants.service.ParticipantService;

/**
 * Row S01: the two answers every feature leans on while its neighbours are still stubs: a stub operation answers 501 and an
 * invalid body answers 400 with field errors, both as {@code application/problem+json}. Also proves the security
 * baseline of the slice: public routes are open, mutations need the CSRF token, protected routes answer 401.
 */
@WebMvcTest(controllers = ParticipantController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class StubEndpointWebMvcTest {

    private static final String VALID_JOIN = """
            {
              "commandId": "5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11",
              "sessionCode": "K7QM2X",
              "alias": "Robo",
              "robotName": "Bolt",
              "avatar": {"bodyColor": "SKY", "eyeStyle": "ROUND", "detail": "NONE"}
            }
            """;

    private static final String INVALID_JOIN = """
            {
              "commandId": "5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11",
              "sessionCode": "K7QM2X",
              "alias": "x",
              "robotName": "Bolt"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ParticipantService participantService;

    @BeforeEach
    void joinIsStillAStub() {
        // the skeleton stub of the service is gone; a port that is still unimplemented throws this exception
        when(participantService.joinSession(any(JoinRequest.class)))
                .thenThrow(new UnsupportedOperationException("ParticipantService.joinSession is not implemented"));
    }

    @Test
    // red when the mapping of UnsupportedOperationException to 501 is replaced by a 500 mapping
    void stubOperation_answers501AsProblemJson() throws Exception {
        mvc.perform(post("/api/v1/join").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID_JOIN))
                .andExpect(status().isNotImplemented())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(501))
                .andExpect(jsonPath("$.type").value("urn:neurorobot:problem:not-implemented"))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.instance").value("/api/v1/join"));
    }

    @Test
    void invalidBody_answers400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/v1/join").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(INVALID_JOIN))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.type").value("urn:neurorobot:problem:validation-failed"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("alias")))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("avatar")));
    }

    @Test
    void malformedJson_answers400MalformedRequest() throws Exception {
        mvc.perform(post("/api/v1/join").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void mutationWithoutCsrfToken_answers403CsrfInvalid() throws Exception {
        mvc.perform(post("/api/v1/join").contentType(MediaType.APPLICATION_JSON).content(VALID_JOIN))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void protectedRouteWithoutCookie_answers401Unauthenticated() throws Exception {
        mvc.perform(post("/api/v1/player/heartbeat").with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void invalidPathParameter_answers400WithFieldError() throws Exception {
        mvc.perform(get("/api/v1/sessions/by-code/bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("code"));
    }
}
