package ua.nure.neurorobot.auth.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;

/** Answers a request without a valid cookie with 401 {@code UNAUTHENTICATED} as problem details. */
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ProblemResponseWriter problems;

    /**
     * @param problems writer of the error answer
     */
    public ProblemAuthenticationEntryPoint(ProblemResponseWriter problems) {
        this.problems = problems;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        problems.write(request, response, ProblemCode.UNAUTHENTICATED, "The cookie is missing, expired or revoked.");
    }
}
