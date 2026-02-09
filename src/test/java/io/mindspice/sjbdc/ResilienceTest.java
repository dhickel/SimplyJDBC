package io.mindspice.sjbdc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ResilienceTest {
    private File dbFile;
    private SQLiteDataSource dataSource;
    private SimplyJDBC db;

    @BeforeEach
    void setUp() throws IOException {
        dbFile = File.createTempFile("resilience_test", ".db");
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
        db = new SimplyJDBC();
    }

    @AfterEach
    void tearDown() throws IOException {
        if (dbFile != null && dbFile.exists()) {
            Files.delete(dbFile.toPath());
        }
    }

    record AnyRow(int id) {}

    @Test
    @DisplayName("Resilience: Invalid SQL Syntax")
    void testInvalidSql() {
        String sql = "SELEC * FROM nothing"; // Typo
        SjResult<AnyRow> result = db.query(dataSource, sql, AnyRow.class);

        assertTrue(result.isFailure());
        assertTrue(result.error().isPresent());
        // Should contain SQL error info
        assertTrue(result.error().get().getMessage().toLowerCase().contains("syntax") 
                || result.error().get().getCause().getMessage().toLowerCase().contains("syntax"));
    }

    @Test
    @DisplayName("Resilience: Table Not Found")
    void testTableNotFound() {
        SjResult<AnyRow> result = db.query(dataSource, "SELECT * FROM non_existent_table", AnyRow.class);

        assertTrue(result.isFailure());
        // SQLite error: no such table
        assertTrue(result.error().get().getCause().getMessage().contains("no such table"));
    }

    @Test
    @DisplayName("Resilience: Closed Connection")
    void testClosedConnection() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            conn.close();
            SjResult<AnyRow> result = db.query(conn, "SELECT 1", AnyRow.class);

            assertTrue(result.isFailure());
            assertTrue(result.error().get().getMessage().toLowerCase().contains("closed") 
                    || result.error().get().getCause().getMessage().toLowerCase().contains("closed"));
        }
    }

    @Test
    @DisplayName("Resilience: SjResult Monad Combinators on Failure")
    void testResultCombinators() {
        SjResult<AnyRow> failed = SjResult.failure(new SjException("Test Error"));
        AtomicBoolean successCalled = new AtomicBoolean(false);
        AtomicBoolean errorCalled = new AtomicBoolean(false);

        // 1. map() should not run
        SjResult<String> mapped = failed.map(rows -> {
            throw new RuntimeException("Should not run");
        });
        assertTrue(mapped.isFailure());
        assertEquals("Test Error", mapped.error().get().getMessage());

        // 2. onSuccess should not run
        failed.onSuccess(rows -> successCalled.set(true));
        assertFalse(successCalled.get());

        // 3. onError should run
        failed.onError(e -> errorCalled.set(true));
        assertTrue(errorCalled.get());

        // 4. accessors should throw
        assertThrows(SjException.class, failed::rows);
        assertThrows(SjException.class, failed::first);
        assertThrows(SjException.class, failed::size);
        assertThrows(SjException.class, failed::isEmpty);
    }
    
    @Test
    @DisplayName("Resilience: Heavy Load (Batch Insert & Read)")
    void testHeavyLoad() {
        // Create table
        db.executeUpdate(dataSource, "CREATE TABLE heavy (id INTEGER, data TEXT)", List.of());
        
        // Batch insert 5000 rows
        int count = 5000;
        List<List<?>> batch = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            batch.add(List.of(i, "Data-" + i));
        }
        
        SjResult<int[]> batchResult = db.executeBatch(dataSource, "INSERT INTO heavy (id, data) VALUES (?, ?)", batch);
        assertTrue(batchResult.isSuccess());
        assertEquals(count, batchResult.rows().get(0).length);
        
        // Read back
        record HeavyRow(int id, String data) {}
        SjResult<HeavyRow> readResult = db.query(dataSource, "SELECT * FROM heavy", HeavyRow.class);
        
        assertTrue(readResult.isSuccess());
        assertEquals(count, readResult.size());
    }

    @Test
    @DisplayName("Resilience: Null Batch Parameters")
    void testNullBatchParams() {
        db.executeUpdate(dataSource, "CREATE TABLE batch_test (id INTEGER)", List.of());

        SjResult<int[]> result = db.executeBatch(dataSource, "INSERT INTO batch_test (id) VALUES (?)", null);

        assertTrue(result.isSuccess());
        assertEquals(0, result.rows().get(0).length);
    }
}
