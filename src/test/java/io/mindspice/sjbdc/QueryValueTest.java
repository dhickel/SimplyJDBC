package io.mindspice.sjbdc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QueryValueTest {
    private File dbFile;
    private SQLiteDataSource dataSource;
    private SimplyJDBC db;

    @BeforeEach
    void setUp() throws IOException {
        dbFile = File.createTempFile("query_value", ".db");
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
        db = new SimplyJDBC();

        db.executeUpdate(
                dataSource,
                "CREATE TABLE scalar_values (id INTEGER PRIMARY KEY, text_val TEXT, bool_val TEXT, enum_val TEXT)",
                List.of()
        );
    }

    @AfterEach
    void tearDown() throws IOException {
        if (dbFile != null && dbFile.exists()) {
            Files.delete(dbFile.toPath());
        }
    }

    private enum Status {
        ACTIVE,
        INACTIVE
    }

    @Test
    @DisplayName("queryValue: Numeric string coercion")
    void testNumericStringCoercion() {
        db.executeUpdate(
                dataSource,
                "INSERT INTO scalar_values (id, text_val) VALUES (?, ?)",
                List.of(1, "123")
        );

        SjResult<SjScalar<Integer>> result = db.queryValue(
                dataSource,
                "SELECT text_val FROM scalar_values WHERE id = ?",
                List.of(1),
                Integer.class
        );

        assertTrue(result.isSuccess());
        assertEquals(123, result.first().orElseThrow().value());
    }

    @Test
    @DisplayName("queryValue: Boolean string coercion")
    void testBooleanStringCoercion() {
        db.executeUpdate(
                dataSource,
                "INSERT INTO scalar_values (id, bool_val) VALUES (?, ?)",
                List.of(2, "yes")
        );
        db.executeUpdate(
                dataSource,
                "INSERT INTO scalar_values (id, bool_val) VALUES (?, ?)",
                List.of(3, "0")
        );

        SjResult<SjScalar<Boolean>> yesResult = db.queryValue(
                dataSource,
                "SELECT bool_val FROM scalar_values WHERE id = ?",
                List.of(2),
                Boolean.class
        );
        SjResult<SjScalar<Boolean>> zeroResult = db.queryValue(
                dataSource,
                "SELECT bool_val FROM scalar_values WHERE id = ?",
                List.of(3),
                Boolean.class
        );

        assertTrue(yesResult.isSuccess());
        assertTrue(zeroResult.isSuccess());
        assertEquals(Boolean.TRUE, yesResult.first().orElseThrow().value());
        assertEquals(Boolean.FALSE, zeroResult.first().orElseThrow().value());
    }

    @Test
    @DisplayName("queryValue: Enum strict mapping")
    void testEnumMappingStrictness() {
        db.executeUpdate(
                dataSource,
                "INSERT INTO scalar_values (id, enum_val) VALUES (?, ?)",
                List.of(4, "active")
        );

        SjOptions lenientOptions = SjOptions.builder()
                .strictEnumMapping(false)
                .build();
        SimplyJDBC lenientDb = new SimplyJDBC(lenientOptions);

        SjResult<SjScalar<Status>> lenientResult = lenientDb.queryValue(
                dataSource,
                "SELECT enum_val FROM scalar_values WHERE id = ?",
                List.of(4),
                Status.class
        );

        assertTrue(lenientResult.isSuccess());
        assertEquals(Status.ACTIVE, lenientResult.first().orElseThrow().value());

        SjOptions strictOptions = SjOptions.builder()
                .strictEnumMapping(true)
                .build();
        SimplyJDBC strictDb = new SimplyJDBC(strictOptions);
        SjResult<SjScalar<Status>> strictResult = strictDb.queryValue(
                dataSource,
                "SELECT enum_val FROM scalar_values WHERE id = ?",
                List.of(4),
                Status.class
        );

        assertTrue(strictResult.isFailure());
        assertTrue(strictResult.error().isPresent());
        assertTrue(strictResult.error().get().getCause() instanceof IllegalArgumentException);
    }

    @Test
    @DisplayName("queryValue: NULL scalar is distinct")
    void testNullScalar() {
        db.executeUpdate(
                dataSource,
                "INSERT INTO scalar_values (id, text_val) VALUES (?, ?)",
                Arrays.asList(5, null)
        );

        SjResult<SjScalar<String>> result = db.queryValue(
                dataSource,
                "SELECT text_val FROM scalar_values WHERE id = ?",
                List.of(5),
                String.class
        );

        assertTrue(result.isSuccess());
        SjScalar<String> scalar = result.first().orElseThrow();
        assertTrue(scalar.isNull());
        assertNull(scalar.value());
    }
}
