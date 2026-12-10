package ua.nure.neurorobot.auth.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;

/**
 * Answers a refused request with 403 as problem details: {@code CSRF_INVALID} for a missing or wrong CSRF token,
 * {@code FORBIDDEN} for everything else.
 */
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final ProblemResponseWriter problems;

    /**
     * @param problems writer of the error answer
     */
    public ProblemAccessDeniedHandler(ProblemResponseWriter problems) {
        this.problems = problems;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException)
            throws IOException {
        if (accessDeniedException instanceof CsrfException) {
            problems.write(request, response, ProblemCode.CSRF_INVALID,
                    "The CSRF token is missing or wrong. Call GET /api/v1/csrf and send the header X-XSRF-TOKEN.");
        } else {
            problems.write(request, response, ProblemCode.FORBIDDEN, "This caller is not allowed to do that.");
        }
    }
}
