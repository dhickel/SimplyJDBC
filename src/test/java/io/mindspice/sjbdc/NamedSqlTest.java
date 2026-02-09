package io.mindspice.sjbdc;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NamedSqlTest {

    @Test
    void parsesNamedParametersInOrder() {
        NamedSql named = NamedSql.parse(
                "SELECT * FROM t WHERE a = :a AND b = :b",
                Map.of("a", 1, "b", 2),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT * FROM t WHERE a = ? AND b = ?", named.sql());
        assertEquals(List.of(1, 2), named.params());
    }

    @Test
    void skipsStringLiterals() {
        NamedSql named = NamedSql.parse(
                "SELECT ':ignored' AS v WHERE id = :id",
                Map.of("id", 7),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT ':ignored' AS v WHERE id = ?", named.sql());
        assertEquals(List.of(7), named.params());
    }

    @Test
    void handlesEscapedSingleQuotesInStrings() {
        NamedSql named = NamedSql.parse(
                "SELECT 'it''s :ignored' AS v WHERE id = :id",
                Map.of("id", 5),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT 'it''s :ignored' AS v WHERE id = ?", named.sql());
        assertEquals(List.of(5), named.params());
    }

    @Test
    void preservesPostgresCasts() {
        NamedSql named = NamedSql.parse(
                "SELECT now()::date WHERE id = :id",
                Map.of("id", 42),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT now()::date WHERE id = ?", named.sql());
        assertEquals(List.of(42), named.params());
    }

    @Test
    void ignoresLineComments() {
        NamedSql named = NamedSql.parse(
                "SELECT 1 -- :ignored\nWHERE id = :id",
                Map.of("id", 7),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT 1 -- :ignored\nWHERE id = ?", named.sql());
        assertEquals(List.of(7), named.params());
    }

    @Test
    void ignoresBlockComments() {
        NamedSql named = NamedSql.parse(
                "SELECT /* :ignored */ * FROM t WHERE id = :id",
                Map.of("id", 9),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT /* :ignored */ * FROM t WHERE id = ?", named.sql());
        assertEquals(List.of(9), named.params());
    }

    @Test
    void expandsLists() {
        NamedSql named = NamedSql.parse(
                "SELECT * FROM t WHERE id IN (:ids)",
                Map.of("ids", List.of(1, 2, 3)),
                SjOptions.DEFAULT
        );

        assertEquals("SELECT * FROM t WHERE id IN (?, ?, ?)", named.sql());
        assertEquals(List.of(1, 2, 3), named.params());
    }

    @Test
    void errorsOnEmptyListWhenConfigured() {
        SjOptions options = SjOptions.builder()
                .emptyListPolicy(SjOptions.EmptyListPolicy.ERROR)
                .build();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                NamedSql.parse(
                        "SELECT * FROM t WHERE id IN (:ids)",
                        Map.of("ids", List.of()),
                        options
                )
        );

        assertTrue(ex.getMessage().contains("Empty list"));
    }

    @Test
    void errorsOnListExpansionLimit() {
        SjOptions options = SjOptions.builder()
                .maxListExpansion(2)
                .build();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                NamedSql.parse(
                        "SELECT * FROM t WHERE id IN (:ids)",
                        Map.of("ids", List.of(1, 2, 3)),
                        options
                )
        );

        assertTrue(ex.getMessage().contains("max size"));
    }

    @Test
    void errorsOnUnusedParametersInStrictMode() {
        SjOptions options = SjOptions.builder()
                .strictNamedParameters(true)
                .build();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                NamedSql.parse(
                        "SELECT * FROM t WHERE id = :id",
                        Map.of("id", 1, "unused", 2),
                        options
                )
        );

        assertTrue(ex.getMessage().contains("Unused parameter"));
    }
}
