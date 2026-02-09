package io.mindspice.sjbdc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;

final class SjCoercion {
    private SjCoercion() {}

    static Object readColumn(ResultSet rs, String column, Class<?> type, SjOptions options) throws SQLException {
        if (type == String.class) {
            return rs.getString(column);
        }
        if (type == byte[].class) {
            return rs.getBytes(column);
        }
        if (type == BigDecimal.class) {
            return rs.getBigDecimal(column);
        }
        if (type == LocalDateTime.class) {
            Timestamp ts = rs.getTimestamp(column);
            return ts == null ? null : ts.toLocalDateTime();
        }
        if (type == LocalDate.class) {
            Timestamp ts = rs.getTimestamp(column);
            return ts == null ? null : ts.toLocalDateTime().toLocalDate();
        }
        if (type.isEnum()) {
            String text = rs.getString(column);
            @SuppressWarnings("unchecked")
            Class<? extends Enum<?>> enumType = (Class<? extends Enum<?>>) type.asSubclass(Enum.class);
            return coerceEnum(text, (Class) enumType, options.strictEnumMapping());
        }
        Object value = rs.getObject(column);
        return coerceValue(value, type);
    }

    static Object readIndex(ResultSet rs, int index, Class<?> type, SjOptions options) throws SQLException {
        if (type == String.class) {
            return rs.getString(index);
        }
        if (type == byte[].class) {
            return rs.getBytes(index);
        }
        if (type == BigDecimal.class) {
            return rs.getBigDecimal(index);
        }
        if (type == LocalDateTime.class) {
            Timestamp ts = rs.getTimestamp(index);
            return ts == null ? null : ts.toLocalDateTime();
        }
        if (type == LocalDate.class) {
            Timestamp ts = rs.getTimestamp(index);
            return ts == null ? null : ts.toLocalDateTime().toLocalDate();
        }
        if (type.isEnum()) {
            String text = rs.getString(index);
            @SuppressWarnings("unchecked")
            Class<? extends Enum<?>> enumType = (Class<? extends Enum<?>>) type.asSubclass(Enum.class);
            return coerceEnum(text, (Class) enumType, options.strictEnumMapping());
        }
        Object value = rs.getObject(index);
        return coerceValue(value, type);
    }

    @SuppressWarnings("unchecked")
    static <T> T coerceValue(Object value, Class<T> type) {
        if (type == int.class || type == Integer.class) {
            return (T) coerceInteger(value, type == int.class);
        }
        if (type == long.class || type == Long.class) {
            return (T) coerceLong(value, type == long.class);
        }
        if (type == double.class || type == Double.class) {
            return (T) coerceDouble(value, type == double.class);
        }
        if (type == float.class || type == Float.class) {
            return (T) coerceFloat(value, type == float.class);
        }
        if (type == boolean.class || type == Boolean.class) {
            return (T) coerceBoolean(value, type == boolean.class);
        }
        if (value == null) {
            return null;
        }
        if (type.isInstance(value)) {
            return type.cast(value);
        }
        return type.cast(value);
    }

    static Integer coerceInteger(Object value, boolean primitive) {
        if (value == null) {
            return primitive ? 0 : null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(value.toString());
    }

    static Long coerceLong(Object value, boolean primitive) {
        if (value == null) {
            return primitive ? 0L : null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }

    static Double coerceDouble(Object value, boolean primitive) {
        if (value == null) {
            return primitive ? 0D : null;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return Double.parseDouble(value.toString());
    }

    static Float coerceFloat(Object value, boolean primitive) {
        if (value == null) {
            return primitive ? 0F : null;
        }
        if (value instanceof Number number) {
            return number.floatValue();
        }
        return Float.parseFloat(value.toString());
    }

    static Boolean coerceBoolean(Object value, boolean primitive) {
        if (value == null) {
            return primitive ? Boolean.FALSE : null;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        String text = value.toString();
        if (text.isBlank()) {
            return primitive ? Boolean.FALSE : null;
        }
        return text.equalsIgnoreCase("true")
                || text.equalsIgnoreCase("t")
                || text.equalsIgnoreCase("yes")
                || text.equalsIgnoreCase("y")
                || text.equals("1");
    }

    static <E extends Enum<E>> E coerceEnum(String text, Class<E> enumType, boolean strict) {
        if (text == null) {
            return null;
        }
        if (strict) {
            return Enum.valueOf(enumType, text);
        }
        try {
            return Enum.valueOf(enumType, text);
        } catch (IllegalArgumentException ex) {
            for (E enumConstant : enumType.getEnumConstants()) {
                if (enumConstant.name().equalsIgnoreCase(text)) {
                    return enumConstant;
                }
            }
            throw new IllegalArgumentException("No enum constant " + enumType.getName() + " for value: " + text, ex);
        }
    }
}
