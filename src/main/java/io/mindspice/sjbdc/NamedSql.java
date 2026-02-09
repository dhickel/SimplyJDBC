package io.mindspice.sjbdc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class NamedSql {
    private final String sql;
    private final List<Object> params;

    NamedSql(String sql, List<Object> params) {
        this.sql = sql;
        this.params = params;
    }

    String sql() {
        return sql;
    }

    List<Object> params() {
        return params;
    }

    static NamedSql parse(String sql, Map<String, ?> params) {
        return parse(sql, params, SjOptions.DEFAULT);
    }

    static NamedSql parse(String sql, Map<String, ?> params, SjOptions options) {
        return NamedSqlTemplate.compile(sql).bind(params, options);
    }

    static String placeholders(int count) {
        if (count <= 0) {
            return "";
        }
        if (count < PLACEHOLDER_CACHE.length) {
            String cached = PLACEHOLDER_CACHE[count];
            if (cached != null) {
                return cached;
            }
        }
        StringBuilder builder = new StringBuilder(count * 3);
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append('?');
        }
        String result = builder.toString();
        if (count < PLACEHOLDER_CACHE.length) {
            PLACEHOLDER_CACHE[count] = result;
        }
        return result;
    }

    static List<Object> expandValue(Object value, int maxExpansion) {
        if (value == null) {
            return null;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> items = new ArrayList<>();
            for (Object item : iterable) {
                items.add(item);
                if (items.size() > maxExpansion) {
                    throw new IllegalArgumentException("List expansion exceeds max size: " + maxExpansion);
                }
            }
            return items;
        }
        Class<?> valueClass = value.getClass();
        if (!valueClass.isArray()) {
            return null;
        }
        if (valueClass == byte[].class || valueClass == char[].class) {
            return null;
        }
        int length = java.lang.reflect.Array.getLength(value);
        if (length > maxExpansion) {
            throw new IllegalArgumentException("List expansion exceeds max size: " + maxExpansion);
        }
        List<Object> items = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            items.add(java.lang.reflect.Array.get(value, i));
        }
        return items;
    }

    private static final String[] PLACEHOLDER_CACHE = new String[32];
}
