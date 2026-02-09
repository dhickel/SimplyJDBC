# Mapping

Records only
- Mapping works only with Java records. Non-records throw an error.

Column name mapping
- By default, record component names must match column names.
- If you do not annotate, the mapper uses the component name as the column name.
- There is no automatic name conversion unless you opt in with @SjMapping.
- Use @SjColumn to override.
- Column labels (SQL aliases) are supported and often the simplest approach.

```java
public record User(
  @SjColumn("user_id") int id,
  @SjColumn("first_name") String firstName
) {}
```

Class-level naming strategies
- Use @SjMapping on the record to apply a naming strategy to all components.
- @SjColumn always overrides the strategy for that component.

```java
@SjMapping(SjNamingStrategy.SNAKE_CASE)
public record User(
  int userId,
  String firstName
) {}
```

Available strategies
- EXACT (default): componentName -> componentName
- SNAKE_CASE: componentName -> component_name
- NORMALIZED: case-insensitive, underscore-insensitive matching (componentName -> column label at runtime)
- NORMALIZED resolves against ResultSet metadata and may throw if multiple columns normalize to the same key.

Supported types (default)
- String
- byte[]
- int, Integer
- long, Long
- double, Double
- float, Float
- boolean, Boolean
- BigDecimal
- LocalDate, LocalDateTime (via ResultSet#getTimestamp)
- Enums
- Optional<T>
- All other types use ResultSet#getObject and a simple cast.

Null behavior
- Primitive fields get 0 or false when the column is NULL.
- Wrapper and reference types become null.
- Optional<T> becomes Optional.empty().

Type coercion
- Numbers are coerced to int/long/double/float via Number or string parsing.
- Booleans accept Boolean, numeric nonzero, or strings like true/t/yes/y/1 (case-insensitive).
- Enums are mapped via Enum.valueOf (strict by default, configurable).
- Other types use ResultSet#getObject and return as-is or cast.

Enum mapping
- Uses Enum.valueOf.
- Default is strict case matching (SjOptions.strictEnumMapping(true)).
- Set strictEnumMapping(false) to allow case-insensitive matches.

Optional mapping
- Optional<T> reads the inner type and wraps null as Optional.empty().
- If the Optional type argument cannot be resolved, the raw ResultSet value is used.

Custom adapters
Use @SjAdapter with a SjValueAdapter implementation.
- Adapter instances are cached per record type. Keep them stateless.
- Adapters read by column name, so use SQL aliases or @SjColumn where needed.

```java
public final class YesNoAdapter implements SjValueAdapter<Boolean> {
  @Override
  public Boolean read(ResultSet rs, String column) throws SQLException {
    String val = rs.getString(column);
    return "Y".equalsIgnoreCase(val);
  }
}

public record Account(
  String name,
  @SjAdapter(YesNoAdapter.class) boolean active
) {}
```

Best practices
- Prefer SQL aliases over annotations when you want a single query-specific mapping.
- Use @SjColumn for stable, shared mappings across many queries.
- Use adapters for type conversions that are not reliably handled by ResultSet#getObject.
