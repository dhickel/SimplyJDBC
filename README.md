# SimplyJDBC

Small JDBC mapper for Java records. You write SQL, it maps rows to records and wraps results in SjResult.

Requirements
- Java 17+
- JDBC driver

Install (Maven)
```xml
<dependency>
  <groupId>io.mindspice</groupId>
  <artifactId>simply-jdbc</artifactId>
  <version>0.3.0</version>
</dependency>
```

Basic usage
```java
public record User(int id, String name) {}

SimplyJDBC db = new SimplyJDBC();
String sql = "SELECT id, name FROM users WHERE id = ?";
SjResult<User> result = db.query(dataSource, sql, List.of(1), User.class);

result.onSuccess(rows -> rows.forEach(u -> System.out.println(u.name())))
      .onError(e -> System.err.println(e.getMessage()));
```

Named parameters
```java
String sql = "SELECT id, name FROM users WHERE id IN (:ids)";
var result = db.query(dataSource, sql, Map.of("ids", List.of(1, 2, 3)), User.class);
```

Mapping
- Records only.
- Column names must match record component names unless you use @SjColumn.
- No automatic camelCase/snake_case conversion unless you use @SjMapping.
- @SjMapping(SjNamingStrategy.SNAKE_CASE) applies snake_case conversion at the record level.
- @SjMapping(SjNamingStrategy.NORMALIZED) matches columns case-insensitively and ignores underscores.
- Optional<T> maps NULL to Optional.empty().
- Enums map via Enum.valueOf (strict by default).
- Use @SjAdapter for custom types.

Caching
- Record mappers are cached per record type (built once, reused across queries).
- Named SQL templates are cached per SQL string (LRU size 256).

Transactions
Pass a Connection and manage commit/rollback yourself.
```java
try (Connection conn = dataSource.getConnection()) {
  conn.setAutoCommit(false);
  try {
    db.executeUpdate(conn, "UPDATE accounts SET balance = balance - ? WHERE id = ?", List.of(50, fromId)).rows();
    db.executeUpdate(conn, "UPDATE accounts SET balance = balance + ? WHERE id = ?", List.of(50, toId)).rows();
    conn.commit();
  } catch (SjException e) {
    conn.rollback();
    throw e;
  }
}
```

Docs
- [Introduction](docs/01-introduction.md)
- [Getting Started](docs/02-getting-started.md)
- [Core Concepts](docs/03-core-concepts.md)
- [Mapping](docs/04-mapping.md)
- [Transactions](docs/05-transactions.md)
- [Advanced](docs/06-advanced.md)

License
MIT
