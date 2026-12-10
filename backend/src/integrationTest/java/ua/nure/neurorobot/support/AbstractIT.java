package ua.nure.neurorobot.support;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Base class of integration tests ({@code *IT}): the whole application on a random port against PostgreSQL in a
 * container, with the OpenAPI document switched on. Every IT extends this class and adds no context configuration
 * of its own, so that one application context serves the whole suite.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "neurorobot.docs.enabled=true")
@Import(PostgresTestcontainer.class)
public abstract class AbstractIT {

    private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

    /** HTTP client without a cookie store: tests set the {@code Cookie} header themselves. */
    protected final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    /**
     * Absolute address of a path of the running application.
     *
     * @param path path starting with {@code /}
     * @return the URI
     */
    protected URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    /**
     * Sends a GET request.
     *
     * @param path path starting with {@code /}
     * @return the answer with its body as text
     */
    protected HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Sends a JSON POST request.
     *
     * @param path      path starting with {@code /}
     * @param json      request body
     * @param csrfToken value for the cookie {@code XSRF-TOKEN} and the header {@code X-XSRF-TOKEN}, or null for none
     * @return the answer with its body as text
     */
    protected HttpResponse<String> postJson(String path, String json, String csrfToken) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (csrfToken != null) {
            request.header("Cookie", "XSRF-TOKEN=" + csrfToken).header("X-XSRF-TOKEN", csrfToken);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Calls {@code GET /api/v1/csrf} and returns the token of the answer.
     *
     * @return the CSRF token
     */
    protected String fetchCsrfToken() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/api/v1/csrf");
        Matcher matcher = TOKEN.matcher(response.body());
        if (response.statusCode() != 200 || !matcher.find()) {
            throw new IllegalStateException("GET /api/v1/csrf answered " + response.statusCode() + ": " + response.body());
        }
        return matcher.group(1);
    }
}
