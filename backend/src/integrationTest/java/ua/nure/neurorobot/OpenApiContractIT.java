package ua.nure.neurorobot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import ua.nure.neurorobot.support.AbstractIT;

/**
 * The served OpenAPI document has exactly the operations of the frozen contract
 * {@code docs/contracts/openapi.yaml}: the same (method, path, operationId) triples, nothing missing and nothing
 * extra. A feature that changes a route changes the contract file in the same pull request.
 */
class OpenApiContractIT extends AbstractIT {

    private static final Set<String> METHODS = Set.of("get", "put", "post", "delete", "patch", "head", "options", "trace");

    /** The contract, relative to the Maven module ({@code backend/}); override with {@code -Dneurorobot.contract=...}. */
    private static final Path CONTRACT =
            Path.of(System.getProperty("neurorobot.contract", "../docs/contracts/openapi.yaml"));

    @Test
    void servedOperations_equalTheContract() throws Exception {
        HttpResponse<String> response = get("/v3/api-docs.yaml");
        assertThat(response.statusCode()).as("GET /v3/api-docs.yaml").isEqualTo(200);

        Set<String> served = operations(response.body());
        Set<String> contract = operations(Files.readString(CONTRACT, StandardCharsets.UTF_8));

        assertThat(contract).as("operations of the contract file").hasSize(48);
        assertThat(served).containsExactlyInAnyOrderElementsOf(contract);
    }

    @Test
    void servedDocument_usesTheServerOfTheContract() throws Exception {
        Map<String, Object> document = new Yaml().load(get("/v3/api-docs.yaml").body());

        assertThat(String.valueOf(document.get("servers"))).contains("/api/v1");
        assertThat(String.valueOf(document.get("components"))).contains("nr_admin", "nr_player", "nr_screen");
    }

    // red when: SessionSnapshot.stage is bounded by @Max(3L) again, or any other stage bound differs from the contract
    @Test
    void I07_servedStageBounds_equalTheContract() throws Exception {
        Map<String, Object> served = new Yaml().load(get("/v3/api-docs.yaml").body());
        Map<String, Object> contract = new Yaml().load(Files.readString(CONTRACT, StandardCharsets.UTF_8));

        for (Map<String, Object> document : List.of(served, contract)) {
            String which = document == served ? "served " : "contract ";
            assertThat(at(document, "info", "version")).as(which + "version").isEqualTo("1.1.0");
            assertBound(document, which, 6, "SessionSnapshot", "stage", "maximum");
            assertBound(document, which, 2, "UnlockStageRequest", "stage", "minimum");
            assertBound(document, which, 5, "UnlockStageRequest", "stage", "maximum");
            assertBound(document, which, 5, "StageProgressDto", "stageNo", "maximum");
            assertBound(document, which, 5, "LeaderboardRowDto", "completedStages", "maximum");
            assertBound(document, which, 2, "WorldViewDto", "levels", "minItems");
            assertBound(document, which, 5, "WorldViewDto", "levels", "maxItems");
            assertBound(document, which, 2, "PlayerSnapshot", "stages", "minItems");
            assertBound(document, which, 5, "PlayerSnapshot", "stages", "maxItems");
            assertBound(document, which, 5, "LeaderboardRowDto", "stageScores", "maxItems");
            assertBound(document, which, 15, "AttemptListResponse", "items", "maxItems");
            assertBound(document, which, 2, "DashboardAnalyticsDto", "stageSuccessCounts", "minItems");
            assertBound(document, which, 5, "DashboardAnalyticsDto", "stageSuccessCounts", "maxItems");
            List<?> required = (List<?>) at(document, "components", "schemas", "DashboardAnalyticsDto", "required");
            assertThat(required.contains("stageSuccessCounts")).as(which + "required " + required).isTrue();
            Map<?, ?> schema = stageQueryOfListAttempts(document);
            assertThat(((Number) schema.get("minimum")).longValue()).as(which + "stage query minimum").isEqualTo(1L);
            assertThat(((Number) schema.get("maximum")).longValue()).as(which + "stage query maximum").isEqualTo(5L);
        }
    }

    private static Object at(Map<?, ?> document, String... keys) {
        Object node = document;
        for (String key : keys) {
            node = ((Map<?, ?>) node).get(key);
        }
        return node;
    }

    private static void assertBound(Map<?, ?> document, String which, long expected, String schema, String property, String bound) {
        Object value = at(document, "components", "schemas", schema, "properties", property, bound);
        assertThat(value).as(which + schema + "." + property + " " + bound).isInstanceOf(Number.class);
        assertThat(((Number) value).longValue()).as(which + schema + "." + property + " " + bound).isEqualTo(expected);
    }

    /** The schema of the query parameter {@code stage} of listAttempts; a {@code $ref} of the contract is followed. */
    private static Map<?, ?> stageQueryOfListAttempts(Map<?, ?> document) {
        Map<?, ?> operation = (Map<?, ?>) at(document, "paths", "/player/attempts", "get");
        for (Object element : (List<?>) operation.get("parameters")) {
            Map<?, ?> parameter = (Map<?, ?>) element;
            if (parameter.containsKey("$ref")) {
                String reference = (String) parameter.get("$ref");
                parameter = (Map<?, ?>) at(document, "components", "parameters",
                        reference.substring(reference.lastIndexOf('/') + 1));
            }
            if ("stage".equals(parameter.get("name"))) {
                return (Map<?, ?>) parameter.get("schema");
            }
        }
        throw new AssertionError("listAttempts has no parameter stage");
    }

    @SuppressWarnings("unchecked")
    private static Set<String> operations(String yaml) {
        Map<String, Object> document = new Yaml().load(yaml);
        Map<String, Object> paths = (Map<String, Object>) document.get("paths");
        Set<String> operations = new TreeSet<>();
        for (Map.Entry<String, Object> path : paths.entrySet()) {
            Map<String, Object> item = (Map<String, Object>) path.getValue();
            for (Map.Entry<String, Object> entry : item.entrySet()) {
                if (METHODS.contains(entry.getKey())) {
                    Map<String, Object> operation = (Map<String, Object>) entry.getValue();
                    operations.add(entry.getKey().toUpperCase() + " " + path.getKey() + " " + operation.get("operationId"));
                }
            }
        }
        return operations;
    }
}
