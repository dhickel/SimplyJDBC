package io.mindspice.sjbdc;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PostgresIntegrationTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "TEST_POSTGRES_URL", matches = ".+")
    void runsAgainstPostgresWhenConfigured() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        String user = System.getenv("TEST_POSTGRES_USER");
        String password = System.getenv("TEST_POSTGRES_PASSWORD");

        Properties props = new Properties();
        if (user != null && !user.isBlank()) {
            props.setProperty("user", user);
        }
        if (password != null && !password.isBlank()) {
            props.setProperty("password", password);
        }

        try (Connection connection = DriverManager.getConnection(url, props)) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TEMP TABLE test_rows (id INTEGER, name TEXT)");
                statement.execute("INSERT INTO test_rows VALUES (1, 'alpha')");
            }

            SimplyJDBC db = new SimplyJDBC();
            SjResult<Row> rows = db.query(
                    connection,
                    "SELECT id, name FROM test_rows WHERE id = :id",
                    Map.of("id", 1),
                    Row.class
            );

            assertEquals(1, rows.size());
            assertEquals("alpha", rows.rows().get(0).name());
        }
    }

    private record Row(long id, String name) {}
}
