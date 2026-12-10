package ua.nure.neurorobot.infra.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.infra.error.Problems;

/**
 * Refuses a request whose declared body is larger than the configured limit, before anything reads it:
 * 413 with the problem code {@code MALFORMED_REQUEST}. Ordered in front of the security filter chain.
 */
public class RequestSizeLimitFilter extends OncePerRequestFilter implements Ordered {

    private static final int PAYLOAD_TOO_LARGE = 413;

    private final long maxRequestBytes;
    private final ProblemResponseWriter problems;

    /**
     * @param maxRequestBytes largest accepted {@code Content-Length}
     * @param problems        writer of the error answer
     */
    public RequestSizeLimitFilter(long maxRequestBytes, ProblemResponseWriter problems) {
        this.maxRequestBytes = maxRequestBytes;
        this.problems = problems;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > maxRequestBytes) {
            problems.write(response, Problems.of(ProblemCode.MALFORMED_REQUEST, PAYLOAD_TOO_LARGE,
                    "The request body is larger than " + maxRequestBytes + " bytes.", request.getRequestURI()));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
