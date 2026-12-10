package ua.nure.neurorobot.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.support.AbstractIT;

class AdminBootstrapIT extends AbstractIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthProperties auth;

    // red when: the account is not created at start-up, is inactive, or its password is stored unencoded
    @Test
    void I01_startUp_createsTheConfiguredAdminWithAnEncodedPassword() {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT username, active, password_hash FROM admin_accounts WHERE username = ?", auth.admin().username());

        assertThat(row.get("username")).isEqualTo(auth.admin().username());
        assertThat(row.get("active")).isEqualTo(Boolean.TRUE);
        assertThat((String) row.get("password_hash")).startsWith("{bcrypt}").doesNotContain(auth.admin().password());
    }
}
