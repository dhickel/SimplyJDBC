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

import static org.junit.jupiter.api.Assertions.*;

class TypeCoercionTest {
    private File dbFile;
    private SQLiteDataSource dataSource;
    private SimplyJDBC db;

    @BeforeEach
    void setUp() throws IOException {
        dbFile = File.createTempFile("type_coercion", ".db");
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
        db = new SimplyJDBC();

        db.executeUpdate(dataSource, "CREATE TABLE types (id INTEGER PRIMARY KEY, val_int INTEGER, val_real REAL, val_text TEXT, val_bool BOOLEAN)", List.of());
    }

    @AfterEach
    void tearDown() throws IOException {
        if (dbFile != null && dbFile.exists()) {
            Files.delete(dbFile.toPath());
        }
    }

    // --- Records ---
    record StrictRow(@SjColumn("val_int") int valInt, @SjColumn("val_real") double valReal, @SjColumn("val_text") String valText, @SjColumn("val_bool") boolean valBool) {}
    record BoxedRow(@SjColumn("val_int") Integer valInt, @SjColumn("val_real") Double valReal, @SjColumn("val_text") String valText, @SjColumn("val_bool") Boolean valBool) {}
    record WeirdBoolRow(@SjColumn("valBool") boolean valBool) {} // In testBooleanLogic, we alias the column: SELECT val as valBool
    record NumericOverflowRow(@SjColumn("val_int") int valInt) {} // Trying to map Long -> int

    @Test
    @DisplayName("Coercion: Max Values")
    void testMaxValues() {
        db.executeUpdate(dataSource, "INSERT INTO types (val_int, val_real) VALUES (?, ?)", 
            List.of(Integer.MAX_VALUE, Double.MAX_VALUE));

        StrictRow row = db.query(dataSource, "SELECT val_int, val_real, val_text, val_bool FROM types", StrictRow.class)
                .first().orElseThrow();

        assertEquals(Integer.MAX_VALUE, row.valInt());
        assertEquals(Double.MAX_VALUE, row.valReal());
    }

    @Test
    @DisplayName("Coercion: Numeric Widening/Narrowing")
    void testNumericConversions() {
        // DB has Integer (which in SQLite can be 64-bit).
        // Let's insert a small number and read it as Double, Float, Long
        db.executeUpdate(dataSource, "INSERT INTO types (val_int) VALUES (?)", List.of(42));
        
        record NumRow(long asLong, double asDouble, float asFloat) {}
        
        // SQLite is flexible, let's select the same column 3 times
        String sql = "SELECT val_int as asLong, val_int as asDouble, val_int as asFloat FROM types";
        SjResult<NumRow> result = db.query(dataSource, sql, NumRow.class);
        
        assertTrue(result.isSuccess());
        NumRow row = result.first().orElseThrow();
        assertEquals(42L, row.asLong());
        assertEquals(42.0, row.asDouble(), 0.001);
        assertEquals(42.0f, row.asFloat(), 0.001f);
    }
    
    @Test
    @DisplayName("Coercion: Boolean Logic Variations")
    void testBooleanLogic() {
        // Insert various "truthy" and "falsy" values into text/int columns to see how they map to boolean
        db.executeUpdate(dataSource, "CREATE TABLE bool_test (val TEXT)", List.of());
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("true"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("TRUE"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("t"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("yes"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("y"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("1"));
        
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("false"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("0"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of("garbage"));
        db.executeUpdate(dataSource, "INSERT INTO bool_test (val) VALUES (?)", List.of(""));
        
        List<WeirdBoolRow> rows = db.query(dataSource, "SELECT val as valBool FROM bool_test", WeirdBoolRow.class).rows();
        
        // First 6 should be true
        for (int i = 0; i < 6; i++) {
            assertTrue(rows.get(i).valBool(), "Row " + i + " should be true");
        }
        
        // Last 4 should be false
        for (int i = 6; i < 10; i++) {
            assertFalse(rows.get(i).valBool(), "Row " + i + " should be false");
        }
    }

    @Test
    @DisplayName("Coercion: Numeric Overflow (Long -> Int)")
    void testNumericOverflow() {
        // Insert a value larger than Integer.MAX_VALUE
        long tooBig = (long) Integer.MAX_VALUE + 100L;
        db.executeUpdate(dataSource, "INSERT INTO types (val_int) VALUES (?)", List.of(tooBig));

        // Attempt to read it into a record with an 'int' field
        // This is expected to either throw an exception OR truncate/overflow depending on implementation.
        // Looking at RecordMapper.java: 
        // if (value instanceof Number number) { return number.intValue(); }
        // This causes standard Java overflow/truncation (narrowing primitive conversion).
        
        SjResult<NumericOverflowRow> result = db.query(dataSource, "SELECT val_int FROM types", NumericOverflowRow.class);
        
        assertTrue(result.isSuccess());
        int actual = result.first().orElseThrow().valInt();
        // (int) (2147483647 + 100) -> overflowed negative value
        assertEquals((int) tooBig, actual);
    }
    
    @Test
    @DisplayName("Coercion: Null to Primitive Defaults")
    void testNullToPrimitive() {
        db.executeUpdate(dataSource, "INSERT INTO types (val_int, val_bool, val_real) VALUES (NULL, NULL, NULL)", List.of());
        
        SjResult<StrictRow> result = db.query(dataSource, "SELECT val_int, val_real, val_text, val_bool FROM types", StrictRow.class);
        
        assertTrue(result.isSuccess());
        StrictRow row = result.first().orElseThrow();
        
        assertEquals(0, row.valInt());
        assertEquals(0.0, row.valReal());
        assertFalse(row.valBool());
        assertNull(row.valText());
    }

    @Test
    @DisplayName("Coercion: Byte Array Mapping")
    void testByteArrayMapping() {
        db.executeUpdate(dataSource, "CREATE TABLE blob_test (id INTEGER, data BLOB)", List.of());
        byte[] payload = new byte[] {1, 2, 3, 4};
        db.executeUpdate(dataSource, "INSERT INTO blob_test (id, data) VALUES (?, ?)", List.of(1, payload));

        record BlobRow(byte[] data) {}

        SjResult<BlobRow> result = db.query(dataSource, "SELECT data FROM blob_test WHERE id = 1", BlobRow.class);
        assertTrue(result.isSuccess());
        assertArrayEquals(payload, result.first().orElseThrow().data());
    }
}
