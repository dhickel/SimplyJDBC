# Core Concepts

SimplyJDBC
- Stateless and thread safe. Create once, reuse.
- You pass a DataSource or Connection each call.

Connection handling
- DataSource: SimplyJDBC opens and closes the connection.
- Connection: you manage lifecycle (required for transactions).
- With a Connection, SimplyJDBC does not change auto-commit or isolation settings.

Errors and SjException
- SQL and mapping errors are wrapped in SjException.
- Operations return SjResult instead of throwing checked SQLException.
- SjResult.rows/first/isEmpty/size throw SjException if the operation failed.

SjResult
SjResult<T> represents either a success (rows) or a failure (SjException).

Access patterns
```java
SjResult<User> result = db.query(ds, sql, params, User.class);

result.onSuccess(rows -> { /* use rows */ })
      .onError(e -> { /* log */ });

List<User> rows = result.rows();      // throws SjException on failure
Optional<User> first = result.first();
boolean empty = result.isEmpty();
int size = result.size();
```

Handling errors
```java
SjResult<User> result = db.query(ds, sql, params, User.class);

// Pattern 1: explicit error branch
result.onError(e -> log.error("Query failed", e));

// Pattern 2: fail fast (throws SjException on failure)
List<User> rows = result.rows();
```

Transforming results
```java
SjResult<String> names = result.map(rows ->
  rows.stream().map(User::name).toList()
);
```

SjScalar
- Used for scalar queries (queryValue).
- Represents a value or SQL NULL.

```java
SjResult<SjScalar<Long>> count = db.queryValue(ds, "SELECT COUNT(*) FROM users", List.of(), Long.class);
count.first().ifPresent(v -> {
  if (v.isNull()) {
    System.out.println("NULL");
  } else {
    System.out.println(v.value());
  }
});
```

queryValue behavior
- Empty result set returns a success with an empty list.
- A row returns a list containing one SjScalar.
- If multiple rows are returned, only the first row is read.

queryEach
- Streams rows through a handler.
- Returns SjResult<Integer> where the list contains a single handled row count.
- Return false from the handler to stop early.
- Best for large result sets or early-exit scans.

```java
SjResult<Integer> count = db.queryEach(ds, sql, params, User.class, row -> {
  System.out.println(row.name());
  return true;
});
int handled = count.rows().get(0);
```

Batch execution
- executeBatch returns SjResult<int[]> with update counts.
- If batchParams is empty, result is success with an empty int[].

Thread safety
- SimplyJDBC is stateless and thread safe.
- SjOptions and mappers are immutable once created.
