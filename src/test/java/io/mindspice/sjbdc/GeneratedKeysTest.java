package io.mindspice.sjbdc;

import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GeneratedKeysTest {

    @Test
    void returnsGeneratedKeyFromSingleInsert() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys1?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)");
            }

            SimplyJDBC db = new SimplyJDBC();
            String sql = "INSERT INTO users (name) VALUES (?)";
            SjResult<SjScalar<Long>> result = db.executeInsert(dataSource, sql, List.of("Alice"), Long.class);

            assertTrue(result.isSuccess());
            assertEquals(1, result.size());
            assertTrue(result.first().isPresent());

            SjScalar<Long> key = result.first().get();
            assertFalse(key.isNull());
            assertEquals(1L, key.value());
        }
    }

    @Test
    void returnsGeneratedKeysFromMultipleInserts() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys2?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)");
            }

            SimplyJDBC db = new SimplyJDBC();

            // First insert
            String sql = "INSERT INTO users (name) VALUES (?)";
            SjResult<SjScalar<Long>> result1 = db.executeInsert(dataSource, sql, List.of("Alice"), Long.class);
            assertTrue(result1.isSuccess());
            assertEquals(1L, result1.first().get().value());

            // Second insert
            SjResult<SjScalar<Long>> result2 = db.executeInsert(dataSource, sql, List.of("Bob"), Long.class);
            assertTrue(result2.isSuccess());
            assertEquals(2L, result2.first().get().value());

            // Third insert
            SjResult<SjScalar<Long>> result3 = db.executeInsert(dataSource, sql, List.of("Charlie"), Long.class);
            assertTrue(result3.isSuccess());
            assertEquals(3L, result3.first().get().value());
        }
    }

    @Test
    void supportsNamedParametersForInsert() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys3?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, age INTEGER)");
            }

            SimplyJDBC db = new SimplyJDBC();
            String sql = "INSERT INTO users (name, age) VALUES (:name, :age)";
            SjResult<SjScalar<Long>> result = db.executeInsert(
                dataSource,
                sql,
                Map.of("name", "Diana", "age", 30),
                Long.class
            );

            assertTrue(result.isSuccess());
            assertEquals(1, result.size());
            assertEquals(1L, result.first().get().value());
        }
    }

    @Test
    void coercesKeysToRequestedType() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys4?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)");
            }

            SimplyJDBC db = new SimplyJDBC();
            String sql = "INSERT INTO users (name) VALUES (?)";

            // Request Integer type
            SjResult<SjScalar<Integer>> resultInt = db.executeInsert(dataSource, sql, List.of("Eve"), Integer.class);
            assertTrue(resultInt.isSuccess());
            assertEquals(1, resultInt.first().get().value());

            // Request String type
            SjResult<SjScalar<String>> resultStr = db.executeInsert(dataSource, sql, List.of("Frank"), String.class);
            assertTrue(resultStr.isSuccess());
            assertEquals("2", resultStr.first().get().value());
        }
    }

    @Test
    void returnsKeysEvenForNonAutoIncrementTables() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys5?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                // Table without auto-increment (SQLite still returns rowid as generated key)
                statement.execute("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT)");
            }

            SimplyJDBC db = new SimplyJDBC();
            String sql = "INSERT INTO settings (key, value) VALUES (?, ?)";
            SjResult<SjScalar<Long>> result = db.executeInsert(
                dataSource,
                sql,
                List.of("theme", "dark"),
                Long.class
            );

            assertTrue(result.isSuccess());
            // SQLite returns rowid even for non-auto-increment tables
            assertEquals(1, result.size());
            assertFalse(result.isEmpty());
        }
    }

    @Test
    void worksWithConnectionBasedInsert() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys6?mode=memory&cache=shared");

        try (Connection connection = dataSource.getConnection()) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)");
            }

            SimplyJDBC db = new SimplyJDBC();
            connection.setAutoCommit(false);

            String sql = "INSERT INTO users (name) VALUES (?)";
            SjResult<SjScalar<Long>> result = db.executeInsert(connection, sql, List.of("Grace"), Long.class);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.first().get().value());

            connection.commit();
        }
    }

    @Test
    void handlesInsertFailureGracefully() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:file:memdb_keys7?mode=memory&cache=shared");

        try (Connection keepAlive = dataSource.getConnection()) {
            try (Statement statement = keepAlive.createStatement()) {
                statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY, name TEXT UNIQUE NOT NULL)");
                statement.execute("INSERT INTO users (id, name) VALUES (1, 'Existing')");
            }

            SimplyJDBC db = new SimplyJDBC();

            // Try to insert duplicate primary key
            String sql = "INSERT INTO users (id, name) VALUES (?, ?)";
            SjResult<SjScalar<Long>> result = db.executeInsert(
                dataSource,
                sql,
                List.of(1, "Duplicate"),
                Long.class
            );

            assertTrue(result.isFailure());
            assertTrue(result.error().isPresent());
        }
    }
}
