package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "cattree.demo-data=false")
@ActiveProfiles("test")
@Tag("acceptance")
@Tag("health")
class HealthAcceptanceTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void appRunsAgainstTheTestDatabase() {
        String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
        assertThat(database).isEqualTo("cattree_test");
    }

    @Test
    void healthAnswersOk() {
        ApiClient.Response response = new ApiClient(port).get("/api/health");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.contentType()).startsWith("application/json");
        Boolean ok = response.json("$.ok");
        assertThat(ok).isTrue();
    }
}
