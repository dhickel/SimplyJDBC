package io.mindspice.sjbdc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SecurityAndRobustnessTest {
    private File dbFile;
    private SQLiteDataSource dataSource;
    private SimplyJDBC db;

    @BeforeEach
    void setUp() throws IOException {
        dbFile = File.createTempFile("security_test", ".db");
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
        db = new SimplyJDBC();

        // Setup Schema
        db.executeUpdate(dataSource, "CREATE TABLE sensitive_data (id INTEGER PRIMARY KEY, secret TEXT, access_level INTEGER)", List.of());
        db.executeUpdate(dataSource, "INSERT INTO sensitive_data (id, secret, access_level) VALUES (1, 'Password123', 5)", List.of());
        db.executeUpdate(dataSource, "INSERT INTO sensitive_data (id, secret, access_level) VALUES (2, 'TopSecret', 10)", List.of());
        
        // Setup Types Table
        db.executeUpdate(dataSource, "CREATE TABLE types_test (id INTEGER PRIMARY KEY, flag BOOLEAN, created_at TEXT, maybe_num INTEGER)", List.of());
        db.executeUpdate(dataSource, "INSERT INTO types_test (id, flag, created_at, maybe_num) VALUES (1, 1, '2023-01-01 12:00:00', 42)", List.of());
        db.executeUpdate(dataSource, "INSERT INTO types_test (id, flag, created_at, maybe_num) VALUES (2, 0, NULL, NULL)", List.of());
    }

    @AfterEach
    void tearDown() throws IOException {
        if (dbFile != null && dbFile.exists()) {
            Files.delete(dbFile.toPath());
        }
    }

    // --- Records ---
    record SecretRow(int id, String secret, @SjColumn("access_level") int accessLevel) {}
    record TypeRow(int id, boolean flag, @SjColumn("created_at") Optional<LocalDateTime> createdAt, @SjColumn("maybe_num") Optional<Integer> maybeNum) {}
    record PrimitiveRow(int id, boolean flag, @SjColumn("created_at") LocalDateTime createdAt, @SjColumn("maybe_num") int maybeNum) {}

    // --- Security Tests ---

    @Test
    void testSqlInjectionInParameter() {
        // Attempt to inject OR 1=1
        String maliciousInput = "' OR 1=1 --";
        String sql = "SELECT * FROM sensitive_data WHERE secret = :secret";

        List<SecretRow> rows = db.query(dataSource, sql, Map.of("secret", maliciousInput), SecretRow.class)
                .rows();

        // Should return empty because no secret matches the literal string "' OR 1=1 --"
        assertTrue(rows.isEmpty(), "SQL Injection succeeded! Found rows when it shouldn't have.");
    }

    @Test
    void testSqlInjectionInListExpansion() {
        // Attempt injection via list parameter
        List<String> maliciousList = List.of("Password123", "' OR 1=1 --");
        String sql = "SELECT * FROM sensitive_data WHERE secret IN (:secrets)";

        List<SecretRow> rows = db.query(dataSource, sql, Map.of("secrets", maliciousList), SecretRow.class)
                .rows();

        // Should only find the one matching "Password123"
        assertEquals(1, rows.size());
        assertEquals("Password123", rows.get(0).secret());
    }

    // --- Robustness / Edge Cases ---

    @Test
    void testEmptyListPolicyNull() {
        // Default policy is NULL, so IN (:empty) becomes IN (NULL) -> matches nothing
        String sql = "SELECT * FROM sensitive_data WHERE id IN (:ids)";
        List<Integer> empty = Collections.emptyList();

        List<SecretRow> rows = db.query(dataSource, sql, Map.of("ids", empty), SecretRow.class).rows();
        assertTrue(rows.isEmpty());
    }

    @Test
    void testEmptyListPolicyError() {
        SjOptions strictOptions = SjOptions.builder()
                .emptyListPolicy(SjOptions.EmptyListPolicy.ERROR)
                .build();
        SimplyJDBC strictDb = new SimplyJDBC(strictOptions);

        String sql = "SELECT * FROM sensitive_data WHERE id IN (:ids)";
        List<Integer> empty = Collections.emptyList();

        SjResult<SecretRow> result = strictDb.query(dataSource, sql, Map.of("ids", empty), SecretRow.class);
        
        assertTrue(result.isFailure());
        assertNotNull(result.error().get().getCause());
        assertTrue(result.error().get().getCause().getMessage().contains("Empty list"));
    }

    @Test
    void testMissingParameter() {
        String sql = "SELECT * FROM sensitive_data WHERE id = :id";
        SjResult<SecretRow> result = db.query(dataSource, sql, Map.of(), SecretRow.class); // Missing 'id'
        
        assertTrue(result.isFailure());
        assertNotNull(result.error().get().getCause());
        assertTrue(result.error().get().getCause().getMessage().contains("Missing parameter: id"));
    }

    @Test
    void testUnusedParameterStrict() {
        SjOptions strict = SjOptions.builder().strictNamedParameters(true).build();
        SimplyJDBC strictDb = new SimplyJDBC(strict);
        
        String sql = "SELECT * FROM sensitive_data WHERE id = :id";
        SjResult<SecretRow> result = strictDb.query(dataSource, sql, Map.of("id", 1, "extra", "unused"), SecretRow.class);
        
        assertTrue(result.isFailure());
        assertNotNull(result.error().get().getCause());
        assertTrue(result.error().get().getCause().getMessage().contains("Unused parameter"));
    }

    @Test
    void testNullAndOptionalMapping() {
        String sql = "SELECT * FROM types_test ORDER BY id";
        List<TypeRow> rows = db.query(dataSource, sql, TypeRow.class).rows();

        assertEquals(2, rows.size());

        // Row 1: Fully populated
        TypeRow r1 = rows.get(0);
        assertTrue(r1.flag());
        assertTrue(r1.createdAt().isPresent());
        assertEquals(42, r1.maybeNum().get());

        // Row 2: Nulls
        TypeRow r2 = rows.get(1);
        assertFalse(r2.flag()); // 0 -> false
        assertTrue(r2.createdAt().isEmpty()); // NULL -> Empty
        assertTrue(r2.maybeNum().isEmpty()); // NULL -> Empty
    }
    
    @Test
    void testPrimitiveMappingWithNulls() {
        // Mapping NULL DB values to primitive types in Record
        // int -> 0, boolean -> false, object -> null
        String sql = "SELECT * FROM types_test WHERE id = 2"; // The row with nulls
        SjResult<PrimitiveRow> result = db.query(dataSource, sql, PrimitiveRow.class);
        
        // This might fail construction if Record constructor prohibits nulls for objects? 
        // But LocalDateTime is an object, so it will be null.
        // int maybeNum will be 0.
        
        PrimitiveRow row = result.rows().get(0);
        assertEquals(0, row.maybeNum());
        assertNull(row.createdAt());
        assertFalse(row.flag());
    }
    
    // --- Concurrency ---
    
    @Test
    void testConcurrency() throws InterruptedException {
        int threads = 10;
        int iterations = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger failures = new AtomicInteger(0);
        
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    for (int j = 0; j < iterations; j++) {
                         SjResult<SecretRow> res = db.query(dataSource, "SELECT * FROM sensitive_data WHERE id = 1", SecretRow.class);
                         if (res.isFailure() || res.rows().isEmpty()) {
                             failures.incrementAndGet();
                         }
                    }
                } catch (Exception e) {
                    failures.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    latch.countDown();
                }
            });
        }
        
        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();
        
        assertEquals(0, failures.get(), "Concurrent queries failed");
    }
}
