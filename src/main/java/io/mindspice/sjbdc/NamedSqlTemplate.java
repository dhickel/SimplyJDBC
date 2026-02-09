package io.mindspice.sjbdc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class NamedSqlTemplate {
    private final List<Segment> segments;

    private NamedSqlTemplate(List<Segment> segments) {
        this.segments = segments;
    }

    static NamedSqlTemplate compile(String sql) {
        List<Segment> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (inLineComment) {
                current.append(ch);
                if (ch == '\n' || ch == '\r') {
                    inLineComment = false;
                }
                continue;
            }
            if (inBlockComment) {
                current.append(ch);
                if (ch == '*' && i + 1 < sql.length() && sql.charAt(i + 1) == '/') {
                    current.append('/');
                    i++;
                    inBlockComment = false;
                }
                continue;
            }
            if (inSingle) {
                if (ch == '\\' && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    current.append(ch).append('\'');
                    i++;
                    continue;
                }
                if (ch == '\'' && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    current.append("''");
                    i++;
                    continue;
                }
                if (ch == '\'') {
                    inSingle = false;
                }
                current.append(ch);
                continue;
            }
            if (inDouble) {
                if (ch == '"' && i + 1 < sql.length() && sql.charAt(i + 1) == '"') {
                    current.append("\"\"");
                    i++;
                    continue;
                }
                if (ch == '"') {
                    inDouble = false;
                }
                current.append(ch);
                continue;
            }
            if (ch == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                current.append(ch).append('-');
                i++;
                inLineComment = true;
                continue;
            }
            if (ch == '/' && i + 1 < sql.length() && sql.charAt(i + 1) == '*') {
                current.append(ch).append('*');
                i++;
                inBlockComment = true;
                continue;
            }
            if (ch == '\'') {
                inSingle = true;
                current.append(ch);
                continue;
            }
            if (ch == '"') {
                inDouble = true;
                current.append(ch);
                continue;
            }
            if (ch == ':' && i + 1 < sql.length()) {
                char next = sql.charAt(i + 1);
                if (next == ':') {
                    current.append("::");
                    i++;
                    continue;
                }
                if (isIdentifierStart(next)) {
                    int j = i + 1;
                    while (j < sql.length() && isIdentifierPart(sql.charAt(j))) {
                        j++;
                    }
                    String name = sql.substring(i + 1, j);
                    if (current.length() > 0) {
                        segments.add(Segment.text(current.toString()));
                        current.setLength(0);
                    }
                    segments.add(Segment.param(name));
                    i = j - 1;
                    continue;
                }
            }
            current.append(ch);
        }
        if (current.length() > 0) {
            segments.add(Segment.text(current.toString()));
        }
        return new NamedSqlTemplate(List.copyOf(segments));
    }

    NamedSql bind(Map<String, ?> params, SjOptions options) {
        Map<String, ?> safeParams = params == null ? Collections.emptyMap() : params;
        StringBuilder parsed = new StringBuilder();
        List<Object> ordered = new ArrayList<>();
        Set<String> used = new HashSet<>();
        int maxExpansion = options.maxListExpansion();

        for (Segment segment : segments) {
            if (segment.kind == SegmentKind.TEXT) {
                parsed.append(segment.text);
                continue;
            }
            String name = segment.text;
            if (!safeParams.containsKey(name)) {
                throw new IllegalArgumentException("Missing parameter: " + name);
            }
            used.add(name);
            Object value = safeParams.get(name);
            List<Object> expanded = NamedSql.expandValue(value, maxExpansion);
            if (expanded == null) {
                parsed.append('?');
                ordered.add(value);
            } else if (expanded.isEmpty()) {
                if (options.emptyListPolicy() == SjOptions.EmptyListPolicy.ERROR) {
                    throw new IllegalArgumentException("Empty list for parameter: " + name);
                }
                parsed.append("NULL");
            } else {
                parsed.append(NamedSql.placeholders(expanded.size()));
                ordered.addAll(expanded);
            }
        }
        if (options.strictNamedParameters() && !safeParams.isEmpty()) {
            for (String name : safeParams.keySet()) {
                if (!used.contains(name)) {
                    throw new IllegalArgumentException("Unused parameter: " + name);
                }
            }
        }
        return new NamedSql(parsed.toString(), ordered);
    }

    private static boolean isIdentifierStart(char ch) {
        return Character.isLetter(ch) || ch == '_';
    }

    private static boolean isIdentifierPart(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '_';
    }

    private enum SegmentKind {
        TEXT,
        PARAM
    }

    private static final class Segment {
        private final SegmentKind kind;
        private final String text;

        private Segment(SegmentKind kind, String text) {
            this.kind = kind;
            this.text = text;
        }

        static Segment text(String text) {
            return new Segment(SegmentKind.TEXT, text);
        }

        static Segment param(String name) {
            return new Segment(SegmentKind.PARAM, name);
        }
    }
}
