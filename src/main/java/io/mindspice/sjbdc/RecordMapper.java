package io.mindspice.sjbdc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

final class RecordMapper<T> {
    private final MethodHandle constructor;
    private final ComponentReader[] readers;
    private final SjOptions options;
    private final SjNamingStrategy namingStrategy;
    private final ComponentBinding[] bindings;
    private final Map<ResultSet, ComponentReader[]> normalizedReaderCache;
    private final String typeName;

    RecordMapper(Class<T> type, SjOptions options) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException("Only records are supported: " + type.getName());
        }
        this.typeName = type.getName();
        this.options = options == null ? SjOptions.DEFAULT : options;
        SjMapping mapping = type.getAnnotation(SjMapping.class);
        this.namingStrategy = mapping != null ? mapping.value() : SjNamingStrategy.EXACT;
        RecordComponent[] components = type.getRecordComponents();
        this.constructor = findConstructor(type, components);
        this.readers = new ComponentReader[components.length];
        this.bindings = new ComponentBinding[components.length];
        this.normalizedReaderCache = this.namingStrategy == SjNamingStrategy.NORMALIZED
                ? Collections.synchronizedMap(new WeakHashMap<>())
                : null;
        Map<Class<? extends SjValueAdapter<?>>, SjValueAdapter<?>> adapters = new HashMap<>();
        for (int i = 0; i < components.length; i++) {
            RecordComponent component = components[i];
            SjAdapter adapterAnnotation = component.getAnnotation(SjAdapter.class);
            SjValueAdapter<?> adapter = null;
            if (adapterAnnotation != null) {
                adapter = adapters.computeIfAbsent(adapterAnnotation.value(), RecordMapper::newAdapterInstance);
            }
            String column = columnName(component, namingStrategy);
            Class<?> componentType = component.getType();
            boolean hasColumnAnnotation = component.getAnnotation(SjColumn.class) != null;
            boolean isOptional = componentType == Optional.class;
            Class<?> optionalInnerType = null;
            if (isOptional) {
                Type genericType = component.getGenericType();
                if (genericType instanceof ParameterizedType pt) {
                    Type[] args = pt.getActualTypeArguments();
                    if (args.length > 0 && args[0] instanceof Class<?> innerType) {
                        optionalInnerType = innerType;
                    }
                }
            }
            bindings[i] = new ComponentBinding(column, hasColumnAnnotation, adapter, componentType, optionalInnerType);
            if (namingStrategy != SjNamingStrategy.NORMALIZED) {
                readers[i] = buildReader(bindings[i], column);
            }
        }
    }

    T map(ResultSet resultSet) throws SQLException {
        ComponentReader[] activeReaders = readers;
        if (namingStrategy == SjNamingStrategy.NORMALIZED) {
            activeReaders = normalizedReaderCache.get(resultSet);
            if (activeReaders == null) {
                activeReaders = resolveNormalizedReaders(resultSet);
                normalizedReaderCache.put(resultSet, activeReaders);
            }
        }
        Object[] args = new Object[readers.length];
        for (int i = 0; i < activeReaders.length; i++) {
            args[i] = activeReaders[i].read(resultSet);
        }
        try {
            @SuppressWarnings("unchecked")
            T instance = (T) constructor.invokeWithArguments(args);
            return instance;
        } catch (Throwable e) {
            throw new IllegalStateException("Failed to construct record", e);
        }
    }

    private static String columnName(RecordComponent component, SjNamingStrategy strategy) {
        SjColumn annotation = component.getAnnotation(SjColumn.class);
        return annotation != null ? annotation.value() : strategy.toColumnName(component.getName());
    }

    private ComponentReader buildReader(ComponentBinding binding, String column) {
        if (binding.adapter != null) {
            SjValueAdapter<?> adapter = binding.adapter;
            return rs -> adapter.read(rs, column);
        }
        if (binding.isOptional()) {
            if (binding.optionalInnerType != null) {
                ComponentReader innerReader = createReader(column, binding.optionalInnerType);
                return rs -> Optional.ofNullable(innerReader.read(rs));
            }
            return rs -> Optional.ofNullable(rs.getObject(column));
        }
        return createReader(column, binding.componentType);
    }

    private ComponentReader[] resolveNormalizedReaders(ResultSet resultSet) throws SQLException {
        List<String> columns = readColumnLabels(resultSet);
        Map<String, String> normalizedColumns = new HashMap<>(columns.size() * 2);
        for (String column : columns) {
            String key = normalizeColumnKey(column);
            String existing = normalizedColumns.putIfAbsent(key, column);
            if (existing != null && !existing.equals(column)) {
                throw new IllegalStateException(
                        "Ambiguous normalized column key '" + key + "' for '" + existing + "' and '" + column
                                + "' in record " + typeName
                );
            }
        }

        ComponentReader[] resolved = new ComponentReader[bindings.length];
        for (int i = 0; i < bindings.length; i++) {
            ComponentBinding binding = bindings[i];
            String resolvedColumn = null;
            if (binding.hasColumnAnnotation) {
                resolvedColumn = findExactColumn(columns, binding.columnName);
                if (resolvedColumn == null) {
                    String key = normalizeColumnKey(binding.columnName);
                    resolvedColumn = normalizedColumns.get(key);
                }
            } else {
                String key = normalizeColumnKey(binding.columnName);
                resolvedColumn = normalizedColumns.get(key);
            }
            if (resolvedColumn == null) {
                throw new IllegalStateException(
                        "No column found for component '" + binding.columnName + "' in record " + typeName
                );
            }
            resolved[i] = buildReader(binding, resolvedColumn);
        }
        return resolved;
    }

    private static List<String> readColumnLabels(ResultSet resultSet) throws SQLException {
        var meta = resultSet.getMetaData();
        int count = meta.getColumnCount();
        List<String> labels = new ArrayList<>(count);
        Set<String> seen = new HashSet<>(count * 2);
        for (int i = 1; i <= count; i++) {
            String label = meta.getColumnLabel(i);
            if (label == null || label.isBlank()) {
                label = meta.getColumnName(i);
            }
            if (label == null || label.isBlank()) {
                continue;
            }
            if (seen.add(label)) {
                labels.add(label);
            }
        }
        return labels;
    }

    private static String findExactColumn(List<String> columns, String name) {
        for (String column : columns) {
            if (column.equals(name)) {
                return column;
            }
        }
        return null;
    }

    private static String normalizeColumnKey(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '_') {
                continue;
            }
            sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    private static <T> MethodHandle findConstructor(Class<T> type, RecordComponent[] components) {
        Class<?>[] paramTypes = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++) {
            paramTypes[i] = components[i].getType();
        }
        try {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            MethodHandles.Lookup privateLookup = MethodHandles.privateLookupIn(type, lookup);
            return privateLookup.findConstructor(type, MethodType.methodType(void.class, paramTypes));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Canonical record constructor not found", e);
        }
    }

    private ComponentReader createReader(String column, Class<?> type) {
        if (type == String.class) {
            return rs -> rs.getString(column);
        }
        if (type == byte[].class) {
            return rs -> rs.getBytes(column);
        }
        if (type == int.class) {
            return rs -> SjCoercion.coerceInteger(rs.getObject(column), true);
        }
        if (type == Integer.class) {
            return rs -> SjCoercion.coerceInteger(rs.getObject(column), false);
        }
        if (type == long.class) {
            return rs -> SjCoercion.coerceLong(rs.getObject(column), true);
        }
        if (type == Long.class) {
            return rs -> SjCoercion.coerceLong(rs.getObject(column), false);
        }
        if (type == boolean.class) {
            return rs -> SjCoercion.coerceBoolean(rs.getObject(column), true);
        }
        if (type == Boolean.class) {
            return rs -> SjCoercion.coerceBoolean(rs.getObject(column), false);
        }
        if (type == double.class) {
            return rs -> SjCoercion.coerceDouble(rs.getObject(column), true);
        }
        if (type == Double.class) {
            return rs -> SjCoercion.coerceDouble(rs.getObject(column), false);
        }
        if (type == float.class) {
            return rs -> SjCoercion.coerceFloat(rs.getObject(column), true);
        }
        if (type == Float.class) {
            return rs -> SjCoercion.coerceFloat(rs.getObject(column), false);
        }
        if (type == BigDecimal.class) {
            return rs -> rs.getBigDecimal(column);
        }
        if (type == LocalDateTime.class) {
            return rs -> {
                Timestamp ts = rs.getTimestamp(column);
                return ts == null ? null : ts.toLocalDateTime();
            };
        }
        if (type == LocalDate.class) {
            return rs -> {
                Timestamp ts = rs.getTimestamp(column);
                return ts == null ? null : ts.toLocalDateTime().toLocalDate();
            };
        }
        if (type.isEnum()) {
            @SuppressWarnings("unchecked")
            Class<? extends Enum<?>> enumType = (Class<? extends Enum<?>>) type.asSubclass(Enum.class);
            return rs -> SjCoercion.coerceEnum(rs.getString(column), (Class) enumType, options.strictEnumMapping());
        }
        return rs -> rs.getObject(column);
    }

    private static SjValueAdapter<?> newAdapterInstance(Class<? extends SjValueAdapter<?>> type) {
        try {
            var constructor = type.getConstructor();
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to instantiate adapter " + type.getName(), e);
        }
    }

    @FunctionalInterface
    private interface ComponentReader {
        Object read(ResultSet resultSet) throws SQLException;
    }

    private static final class ComponentBinding {
        private final String columnName;
        private final boolean hasColumnAnnotation;
        private final SjValueAdapter<?> adapter;
        private final Class<?> componentType;
        private final Class<?> optionalInnerType;

        private ComponentBinding(String columnName, boolean hasColumnAnnotation, SjValueAdapter<?> adapter,
                                 Class<?> componentType, Class<?> optionalInnerType) {
            this.columnName = columnName;
            this.hasColumnAnnotation = hasColumnAnnotation;
            this.adapter = adapter;
            this.componentType = componentType;
            this.optionalInnerType = optionalInnerType;
        }

        private boolean isOptional() {
            return componentType == Optional.class;
        }
    }
}
