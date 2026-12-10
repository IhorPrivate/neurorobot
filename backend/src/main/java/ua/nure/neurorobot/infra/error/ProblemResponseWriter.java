package ua.nure.neurorobot.infra.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes a problem-details body straight to a servlet response. For code that runs before the controllers
 * (security entry point, access-denied handler, servlet filters), so that those errors have the same shape.
 */
@Component
public class ProblemResponseWriter {

    private final JsonMapper jsonMapper;

    /**
     * @param jsonMapper the application JSON mapper
     */
    public ProblemResponseWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /**
     * Answers with the status of the code.
     *
     * @param request  the request, for the {@code instance} member
     * @param response the response; nothing is written when it is already committed
     * @param code     machine-readable code
     * @param detail   safe human-readable text
     * @throws IOException when the response cannot be written
     */
    public void write(HttpServletRequest request, HttpServletResponse response, ProblemCode code, String detail)
            throws IOException {
        write(response, Problems.of(code, detail, request.getRequestURI()));
    }

    /**
     * Answers with the given problem.
     *
     * @param response the response; nothing is written when it is already committed
     * @param problem  the body; its {@code status} becomes the HTTP status
     * @throws IOException when the response cannot be written
     */
    public void write(HttpServletResponse response, ProblemDetail problem) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(problem.status());
        response.setContentType(Problems.MEDIA_TYPE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(problem));
    }
}
