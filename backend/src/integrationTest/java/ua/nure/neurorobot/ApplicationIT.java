package ua.nure.neurorobot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import ua.nure.neurorobot.support.AbstractIT;

/**
 * The application starts against PostgreSQL: Flyway applied V1, Hibernate validated every entity against it
 * (a wrong mapping stops the context), and the health endpoints answer UP.
 */
class ApplicationIT extends AbstractIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void flyway_appliedVersion1() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success", Integer.class);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void schema_hasThe19TablesOfTheContract() {
        Integer tables = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                        + "AND table_name <> 'flyway_schema_history'", Integer.class);

        assertThat(tables).isEqualTo(19);
    }

    @Test
    void health_isUp() throws Exception {
        HttpResponse<String> response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void livenessAndReadiness_areUp() throws Exception {
        HttpResponse<String> liveness = get("/actuator/health/liveness");
        HttpResponse<String> readiness = get("/actuator/health/readiness");

        assertThat(liveness.statusCode()).isEqualTo(200);
        assertThat(liveness.body()).contains("\"status\":\"UP\"");
        assertThat(readiness.statusCode()).isEqualTo(200);
        assertThat(readiness.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void actuator_exposesNothingButHealth() throws Exception {
        assertThat(get("/actuator/env").statusCode()).isIn(401, 404);
    }
}
