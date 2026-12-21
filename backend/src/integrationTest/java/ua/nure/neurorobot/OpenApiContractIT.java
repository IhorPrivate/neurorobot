package ua.nure.neurorobot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
