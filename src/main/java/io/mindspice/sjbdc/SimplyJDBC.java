package io.mindspice.sjbdc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SimplyJDBC {
    private static final int NAMED_SQL_CACHE_SIZE = 256;
    private final RecordMapperRegistry mapperRegistry;
    private final SjOptions options;
    private final Map<String, NamedSqlTemplate> namedSqlCache;

    public SimplyJDBC() {
        this(SjOptions.DEFAULT);
    }


    public SimplyJDBC(SjOptions options) {
        this.options = options == null ? SjOptions.DEFAULT : options;
        this.mapperRegistry = new RecordMapperRegistry(this.options);
        this.namedSqlCache = createNamedSqlCache();
    }

    public static final List<?> NO_PARAMS = List.of();

    public <T> SjResult<T> query(DataSource dataSource, String sql, Class<T> type) {
        return withConnectionResult(dataSource, connection -> query(connection, sql, List.of(), type));
    }

    public <T> SjResult<T> query(DataSource dataSource, String sql, List<?> params, Class<T> type) {
        return withConnectionResult(dataSource, connection -> query(connection, sql, params, type));
    }

    public <T> SjResult<T> query(DataSource dataSource, String sql, Map<String, ?> params, Class<T> type) {
        return withConnectionResult(dataSource, connection -> query(connection, sql, params, type));
    }

    public <T> SjResult<Integer> queryEach(DataSource dataSource, String sql, List<?> params, Class<T> type,
                             RowHandler<T> handler) {
        return withConnectionResult(dataSource, connection -> queryEach(connection, sql, params, type, handler));
    }

    public <T> SjResult<Integer> queryEach(DataSource dataSource, String sql, Map<String, ?> params, Class<T> type,
                             RowHandler<T> handler) {
        return withConnectionResult(dataSource, connection -> queryEach(connection, sql, params, type, handler));
    }

    public <T> SjResult<SjScalar<T>> queryValue(DataSource dataSource, String sql, List<?> params, Class<T> type) {
        return withConnectionResult(dataSource, connection -> queryValue(connection, sql, params, type));
    }

    public <T> SjResult<SjScalar<T>> queryValue(DataSource dataSource, String sql, Map<String, ?> params, Class<T> type) {
        return withConnectionResult(dataSource, connection -> queryValue(connection, sql, params, type));
    }

    public SjResult<Integer> executeUpdate(DataSource dataSource, String sql, List<?> params) {
        return withConnectionResult(dataSource, connection -> executeUpdate(connection, sql, params));
    }

    public SjResult<Integer> executeUpdate(DataSource dataSource, String sql, Map<String, ?> params) {
        return withConnectionResult(dataSource, connection -> executeUpdate(connection, sql, params));
    }

    public <T> SjResult<SjScalar<T>> executeInsert(DataSource dataSource, String sql, List<?> params, Class<T> keyType) {
        return withConnectionResult(dataSource, connection -> executeInsert(connection, sql, params, keyType));
    }

    public <T> SjResult<SjScalar<T>> executeInsert(DataSource dataSource, String sql, Map<String, ?> params, Class<T> keyType) {
        return withConnectionResult(dataSource, connection -> executeInsert(connection, sql, params, keyType));
    }

    public SjResult<int[]> executeBatch(DataSource dataSource, String sql, List<List<?>> batchParams) {
        return withConnectionResult(dataSource, connection -> executeBatch(connection, sql, batchParams));
    }

    // --- Connection based methods ---

    public <T> SjResult<T> query(Connection connection, String sql, Class<T> type) {
        return query(connection, sql, List.of(), type);
    }

    public <T> SjResult<T> query(Connection connection, String sql, List<?> params, Class<T> type) {
        options.logger().log(sql, params);
        RecordMapper<T> mapper = mapperRegistry.mapperFor(type);
        List<T> results = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    results.add(mapper.map(resultSet));
                }
            }
            return SjResult.success(results);
        } catch (SQLException | RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<T> query(Connection connection, String sql, Map<String, ?> params, Class<T> type) {
        try {
            NamedSql namedSql = bindNamedSql(sql, params);
            return query(connection, namedSql.sql(), namedSql.params(), type);
        } catch (RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<Integer> queryEach(Connection connection, String sql, List<?> params, Class<T> type,
                             RowHandler<T> handler) {
        options.logger().log(sql, params);
        RecordMapper<T> mapper = mapperRegistry.mapperFor(type);
        int count = 0;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    T row = mapper.map(resultSet);
                    count++;
                    if (!handler.handle(row)) {
                        break;
                    }
                }
            }
            return SjResult.success(List.of(count));
        } catch (SQLException | RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<Integer> queryEach(Connection connection, String sql, Map<String, ?> params, Class<T> type,
                             RowHandler<T> handler) {
        try {
            NamedSql namedSql = bindNamedSql(sql, params);
            return queryEach(connection, namedSql.sql(), namedSql.params(), type, handler);
        } catch (RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<SjScalar<T>> queryValue(Connection connection, String sql, List<?> params, Class<T> type) {
        options.logger().log(sql, params);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return SjResult.success(List.of());
                }
                @SuppressWarnings("unchecked")
                T coerced = (T) SjCoercion.readIndex(resultSet, 1, type, options);
                return SjResult.success(List.of(SjScalar.of(coerced)));
            }
        } catch (SQLException | RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<SjScalar<T>> queryValue(Connection connection, String sql, Map<String, ?> params, Class<T> type) {
        try {
            NamedSql namedSql = bindNamedSql(sql, params);
            return queryValue(connection, namedSql.sql(), namedSql.params(), type);
        } catch (RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public SjResult<Integer> executeUpdate(Connection connection, String sql, List<?> params) {
        options.logger().log(sql, params);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParams(statement, params);
            int rows = statement.executeUpdate();
            return SjResult.success(List.of(rows));
        } catch (SQLException | RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public SjResult<Integer> executeUpdate(Connection connection, String sql, Map<String, ?> params) {
        try {
            NamedSql namedSql = bindNamedSql(sql, params);
            return executeUpdate(connection, namedSql.sql(), namedSql.params());
        } catch (RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<SjScalar<T>> executeInsert(Connection connection, String sql, List<?> params, Class<T> keyType) {
        options.logger().log(sql, params);
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindParams(statement, params);
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                List<SjScalar<T>> keys = new ArrayList<>();
                while (resultSet.next()) {
                    @SuppressWarnings("unchecked")
                    T coerced = (T) SjCoercion.readIndex(resultSet, 1, keyType, options);
                    keys.add(SjScalar.of(coerced));
                }
                return SjResult.success(keys);
            }
        } catch (SQLException | RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public <T> SjResult<SjScalar<T>> executeInsert(Connection connection, String sql, Map<String, ?> params, Class<T> keyType) {
        try {
            NamedSql namedSql = bindNamedSql(sql, params);
            return executeInsert(connection, namedSql.sql(), namedSql.params(), keyType);
        } catch (RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    public SjResult<int[]> executeBatch(Connection connection, String sql, List<List<?>> batchParams) {
        if (batchParams == null || batchParams.isEmpty()) {
            options.logger().log(sql, List.of());
            return SjResult.success(List.of(new int[0]));
        }
        options.logger().log(sql, batchParams.get(0)); // Log first batch roughly
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (List<?> params : batchParams) {
                statement.clearParameters();
                bindParams(statement, params);
                statement.addBatch();
            }
            int[] results = statement.executeBatch();
            return SjResult.success(List.of(results));
        } catch (SQLException | RuntimeException e) {
            return SjResult.failure(wrap(e));
        }
    }

    private static void bindParams(PreparedStatement statement, List<?> params) throws SQLException {
        if (params == null || params.isEmpty()) {
            return;
        }
        for (int i = 0; i < params.size(); i++) {
            statement.setObject(i + 1, params.get(i));
        }
    }

    private <T> SjResult<T> withConnectionResult(DataSource dataSource, SqlFunction<Connection, SjResult<T>> function) {
        try (Connection connection = dataSource.getConnection()) {
            return function.apply(connection);
        } catch (SQLException e) {
            return SjResult.failure(new SjException("Failed to open connection", e));
        }
    }

    private SjException wrap(Throwable t) {
        if (t instanceof SjException s) {
            return s;
        }
        return new SjException("Database operation failed", t);
    }

    @FunctionalInterface
    private interface SqlFunction<T, R> {
        R apply(T value) throws SQLException;
    }

    @FunctionalInterface
    public interface RowHandler<T> {
        boolean handle(T row);
    }

    private NamedSql bindNamedSql(String sql, Map<String, ?> params) {
        NamedSqlTemplate template = namedSqlCache.get(sql);
        if (template == null) {
            template = NamedSqlTemplate.compile(sql);
            namedSqlCache.put(sql, template);
        }
        return template.bind(params, options);
    }

    private static Map<String, NamedSqlTemplate> createNamedSqlCache() {
        return Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, NamedSqlTemplate> eldest) {
                return size() > NAMED_SQL_CACHE_SIZE;
            }
        });
    }
}
