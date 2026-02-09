package io.mindspice.sjbdc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ComprehensiveSecurityTest {
    private File dbFile;
    private SQLiteDataSource dataSource;
    private SimplyJDBC db;

    @BeforeEach
    void setUp() throws IOException {
        dbFile = File.createTempFile("security_deep_dive", ".db");
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
        db = new SimplyJDBC();

        // A table that holds user data
        db.executeUpdate(dataSource, "CREATE TABLE users (id INTEGER PRIMARY KEY, username TEXT, password TEXT, role TEXT)", List.of());
        db.executeUpdate(dataSource, "INSERT INTO users (id, username, password, role) VALUES (1, 'admin', 's3cr3t', 'ADMIN')", List.of());
        db.executeUpdate(dataSource, "INSERT INTO users (id, username, password, role) VALUES (2, 'guest', 'guest', 'GUEST')", List.of());
    }

    @AfterEach
    void tearDown() throws IOException {
        if (dbFile != null && dbFile.exists()) {
            Files.delete(dbFile.toPath());
        }
    }

    record UserRow(int id, String username, String password, String role) {}

    @Test
    @DisplayName("Security: Tautology Injection (' OR '1'='1)")
    void testTautologyInjection() {
        String maliciousInput = "' OR '1'='1";
        String sql = "SELECT * FROM users WHERE username = :username";

        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("username", maliciousInput), UserRow.class);

        assertTrue(result.isSuccess());
        assertTrue(result.rows().isEmpty(), "Should not return any rows for tautology input");
    }

    @Test
    @DisplayName("Security: Union Injection (UNION SELECT ...)")
    void testUnionInjection() {
        // Attempt to extract data from sqlite_master or inject a fake row
        String maliciousInput = "admin' UNION SELECT 999, 'hacked', 'hacked', 'GOD' --";
        String sql = "SELECT * FROM users WHERE username = :username";

        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("username", maliciousInput), UserRow.class);

        assertTrue(result.isSuccess());
        assertTrue(result.rows().isEmpty(), "Should not execute UNION injection");
    }

    @Test
    @DisplayName("Security: Comment Injection (admin' --)")
    void testCommentInjection() {
        // Attempt to bypass password check by commenting it out
        String maliciousUser = "admin' --";
        String sql = "SELECT * FROM users WHERE username = :username AND password = 'wrong'";

        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("username", maliciousUser), UserRow.class);

        assertTrue(result.isSuccess());
        assertTrue(result.rows().isEmpty(), "Should not interpret -- as comment when bound as parameter");
    }

    @Test
    @DisplayName("Security: Sleep/Blind SQL Injection")
    void testBlindInjection() {
        // SQLite doesn't have SLEEP(), but has randomblob() or similar. 
        // We test that the input is literal.
        String maliciousInput = "admin' AND randomblob(100000000) IS NOT NULL --";
        String sql = "SELECT * FROM users WHERE username = :username";

        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("username", maliciousInput), UserRow.class);

        assertTrue(result.isSuccess());
        assertTrue(result.rows().isEmpty());
    }

    @Test
    @DisplayName("Security: List Expansion Injection")
    void testListExpansionInjection() {
        // Injecting malicious SQL into a list parameter
        List<String> maliciousList = List.of("admin", "guest' OR '1'='1");
        String sql = "SELECT * FROM users WHERE username IN (:names)";

        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("names", maliciousList), UserRow.class);

        assertTrue(result.isSuccess());
        assertEquals(1, result.size());
        assertEquals("admin", result.rows().get(0).username());
        // The second entry "guest' OR '1'='1" should be treated as a literal string name, not SQL
    }

    @Test
    @DisplayName("Security: Weird Characters / Unicode")
    void testUnicodeAndControlChars() {
        String weirdInput = "admin\u0000\n\r\t\b'\"\\"; // Null byte, newlines, quotes
        String sql = "SELECT * FROM users WHERE username = :username";

        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("username", weirdInput), UserRow.class);

        assertTrue(result.isSuccess());
        assertTrue(result.rows().isEmpty(), "Should handle control chars safely");
    }
    
    @Test
    @DisplayName("Security: Attempt to break Named Parameter Parsing")
    void testNamedParamParsingBreak() {
        // Trying to confuse the parser with colons in strings
        String input = "val";
        String sql = "SELECT * FROM users WHERE username = :user AND 'constant:value' = 'constant:value'";
        
        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("user", "admin"), UserRow.class);
        
        assertTrue(result.isSuccess());
        assertEquals(1, result.size());
        assertEquals("admin", result.rows().get(0).username());
    }

    @Test
    @DisplayName("Security: Large Payload")
    void testLargePayload() {
        StringBuilder sb = new StringBuilder();
        for(int i=0; i<5000; i++) sb.append("A");
        String largeInput = sb.toString();

        String sql = "SELECT * FROM users WHERE username = :username";
        SjResult<UserRow> result = db.query(dataSource, sql, Map.of("username", largeInput), UserRow.class);

        assertTrue(result.isSuccess());
        assertTrue(result.rows().isEmpty());
    }
}
