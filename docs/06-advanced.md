# Advanced

Named parameters
- Use :name placeholders.
- Lists and arrays expand for IN clauses.
- Empty list handling uses SjOptions.emptyListPolicy (default NULL).
- Extra keys in the map are an error by default (strictNamedParameters=true).
- Missing keys are always an error.
- Placeholders inside SQL strings and comments are ignored.
- PostgreSQL :: casts are supported (use ::, not :).

```java
String sql = "SELECT * FROM users WHERE id IN (:ids)";
var result = db.query(ds, sql, Map.of("ids", List.of(1, 2, 3)), User.class);
```

List expansion limits
- SjOptions.maxListExpansion controls the maximum expanded list size (default 10000).
- Exceeding the limit throws an IllegalArgumentException.
- byte[] and char[] are treated as scalar values (not expanded).

Batch updates
```java
String sql = "INSERT INTO events (id, type) VALUES (?, ?)";
List<List<?>> batch = List.of(
  List.of(1, "LOGIN"),
  List.of(2, "LOGOUT")
);
SjResult<int[]> result = db.executeBatch(ds, sql, batch);
int[] counts = result.rows().isEmpty() ? new int[0] : result.rows().get(0);
```

Options
```java
SjOptions options = SjOptions.builder()
  .strictNamedParameters(true)
  .strictEnumMapping(true)
  .emptyListPolicy(SjOptions.EmptyListPolicy.NULL)
  .maxListExpansion(10_000)
  .logger(SjLogger.NO_OP)
  .build();

SimplyJDBC db = new SimplyJDBC(options);
```

Logging
- SjLogger.SYSTEM_OUT logs SQL plus parameter count (not values).
- Provide your own SjLogger for integration with SLF4J/Log4j.
- Best practice: avoid logging sensitive data; log at debug level only.

```java
public final class Slf4jSjLogger implements SjLogger {
  private static final Logger log = LoggerFactory.getLogger(Slf4jSjLogger.class);
  @Override
  public void log(String sql, List<?> params) {
    if (log.isDebugEnabled()) {
      log.debug("SQL: {} | Params: {}", sql, params);
    }
  }
}
```

Caching
- Record mappers are cached per record type.
- Mapper construction (annotation scanning, constructor lookup, reader creation) happens once per record type.
- NORMALIZED mapping reads ResultSet metadata once per ResultSet and caches resolved readers for that ResultSet.
- Named SQL templates are cached per SQL string (LRU size 256).
- PreparedStatements are not cached.

Generated keys from inserts
Use executeInsert to retrieve auto-generated keys from INSERT statements.

```java
String sql = "INSERT INTO users (name) VALUES (?)";
SjResult<SjScalar<Long>> result = db.executeInsert(ds, sql, List.of("Alice"), Long.class);

result.first().ifPresent(key -> System.out.println("Generated ID: " + key.value()));
```

Named parameters are supported:
```java
String sql = "INSERT INTO users (name) VALUES (:name)";
SjResult<SjScalar<Long>> result = db.executeInsert(ds, sql, Map.of("name", "Bob"), Long.class);
```

Behavior:
- Returns SjResult<SjScalar<T>> containing a list of generated keys (one per inserted row).
- Uses JDBC's Statement.RETURN_GENERATED_KEYS.
- The key type parameter is required (e.g., Long.class, Integer.class, String.class).
- Keys are coerced using the same type conversion as queryValue.
- For multi-row inserts (if supported by the database), returns one key per row.

Limitations
- There is no streaming ResultSet API beyond queryEach.

Thread safety
- SimplyJDBC is stateless and thread safe.
- Record mappers and named SQL templates are cached in thread-safe structures.
