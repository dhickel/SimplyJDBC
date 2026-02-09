package io.mindspice.sjbdc;

import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SjSqliteIntegrationTest {

    @Test
    void mapsRecordsAndAdapters() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb1?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE strains (id INTEGER, name TEXT, breeder_slug TEXT, flowering_time INTEGER)");
                statement.execute("INSERT INTO strains VALUES (1, 'Alpha', 'breeder-a', 8)");
                statement.execute("INSERT INTO strains VALUES (2, 'Beta', 'breeder-b', 12)");
                statement.execute("CREATE TABLE flags (value TEXT)");
                statement.execute("INSERT INTO flags VALUES ('yes')");
            }

            SimplyJDBC db = new SimplyJDBC();
            SjResult<StrainRow> rows = db.query(
                    dataSource,
                    "SELECT id, name, breeder_slug, flowering_time FROM strains WHERE flowering_time > ?",
                    List.of(10),
                    StrainRow.class
            );

            assertTrue(rows.isSuccess());
            assertEquals(1, rows.size());
            assertEquals("Beta", rows.rows().get(0).name());

            SjResult<FlagRow> flags = db.query(
                    dataSource,
                    "SELECT value FROM flags",
                    List.of(),
                    FlagRow.class
            );

            assertTrue(flags.isSuccess());
            assertEquals(1, flags.size());
            assertTrue(flags.rows().get(0).active());
        }
    }

    @Test
    void honorsStrictEnumMapping() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb2?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE status (value TEXT)");
                statement.execute("INSERT INTO status VALUES ('active')");
            }

            SjOptions lenientOptions = SjOptions.builder()
                    .strictEnumMapping(false)
                    .build();
            SimplyJDBC lenientDb = new SimplyJDBC(lenientOptions);
            SjResult<StatusRow> rows = lenientDb.query(
                    dataSource,
                    "SELECT value AS status FROM status",
                    List.of(),
                    StatusRow.class
            );

            assertTrue(rows.isSuccess());
            assertEquals(Status.ACTIVE, rows.rows().get(0).status());

            SjOptions options = SjOptions.builder()
                    .strictEnumMapping(true)
                    .build();
            SimplyJDBC strictDb = new SimplyJDBC(options);

            SjResult<StatusRow> strictResult = strictDb.query(
                    dataSource,
                    "SELECT value AS status FROM status",
                    List.of(),
                    StatusRow.class
            );
            
            assertTrue(strictResult.isFailure());
            assertTrue(strictResult.error().get().getCause() instanceof IllegalArgumentException);
        }
    }

    @Test
    void mapsOptionalFields() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb3?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER, bio TEXT)");
                statement.execute("INSERT INTO users VALUES (1, 'Hello World')");
                statement.execute("INSERT INTO users VALUES (2, NULL)");
            }

            SimplyJDBC db = new SimplyJDBC();
            SjResult<UserRow> rows = db.query(
                    dataSource,
                    "SELECT id, bio FROM users ORDER BY id ASC",
                    List.of(),
                    UserRow.class
            );

            assertTrue(rows.isSuccess());
            assertEquals(2, rows.size());
            
            UserRow user1 = rows.rows().get(0);
            assertEquals(1, user1.id());
            assertTrue(user1.bio().isPresent());
            assertEquals("Hello World", user1.bio().get());

            UserRow user2 = rows.rows().get(1);
            assertEquals(2, user2.id());
            assertTrue(user2.bio().isEmpty());
        }
    }

    @Test
    void mapsNormalizedColumns() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb4?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (user_id INTEGER, first_name TEXT)");
                statement.execute("INSERT INTO users VALUES (7, 'Rosa')");
            }

            SimplyJDBC db = new SimplyJDBC();
            SjResult<NormalizedUserRow> rows = db.query(
                    dataSource,
                    "SELECT user_id AS USER_ID, first_name AS FIRST_NAME FROM users",
                    List.of(),
                    NormalizedUserRow.class
            );

            assertTrue(rows.isSuccess());
            assertEquals(1, rows.size());
            NormalizedUserRow row = rows.rows().get(0);
            assertEquals(7, row.userId());
            assertEquals("Rosa", row.firstName());
        }
    }

    @Test
    void normalizedMappingFailsOnAmbiguousColumns() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb5?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (user_id INTEGER, user__id INTEGER)");
                statement.execute("INSERT INTO users VALUES (1, 2)");
            }

            SimplyJDBC db = new SimplyJDBC();
            SjResult<NormalizedUserRow> result = db.query(
                    dataSource,
                    "SELECT user_id, user__id FROM users",
                    List.of(),
                    NormalizedUserRow.class
            );

            assertTrue(result.isFailure());
            assertTrue(result.error().get() instanceof SjException);
            Throwable cause = result.error().get().getCause();
            assertNotNull(cause);
            assertTrue(cause instanceof IllegalStateException);
            assertTrue(cause.getMessage().contains("Ambiguous normalized column key"));
        }
    }

    @Test
    void normalizedMappingRespectsSjColumnOverride() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb6?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (user_id INTEGER, user_name TEXT)");
                statement.execute("INSERT INTO users VALUES (9, 'Nova')");
            }

            SimplyJDBC db = new SimplyJDBC();
            SjResult<NormalizedOverrideRow> rows = db.query(
                    dataSource,
                    "SELECT user_id, user_name FROM users",
                    List.of(),
                    NormalizedOverrideRow.class
            );

            assertTrue(rows.isSuccess());
            assertEquals(1, rows.size());
            NormalizedOverrideRow row = rows.rows().get(0);
            assertEquals(9, row.userId());
            assertEquals("Nova", row.name());
        }
    }

    private record StrainRow(
            long id,
            String name,
            @SjColumn("breeder_slug") String breederSlug,
            @SjColumn("flowering_time") Integer floweringTime
    ) {}

    private record FlagRow(@SjColumn("value") @SjAdapter(YesNoAdapter.class) boolean active) {}

    private enum Status {
        ACTIVE,
        INACTIVE
    }

    private record StatusRow(Status status) {}

    private record UserRow(int id, Optional<String> bio) {}

    @SjMapping(SjNamingStrategy.NORMALIZED)
    private record NormalizedUserRow(int userId, String firstName) {}

    @SjMapping(SjNamingStrategy.NORMALIZED)
    private record NormalizedOverrideRow(int userId, @SjColumn("user_name") String name) {}

    public static final class YesNoAdapter implements SjValueAdapter<Boolean> {
        public YesNoAdapter() {}

        @Override
        public Boolean read(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
            String value = resultSet.getString(column);
            return value != null && value.equalsIgnoreCase("yes");
        }
    }
}
