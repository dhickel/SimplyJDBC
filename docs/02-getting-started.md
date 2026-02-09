# Getting Started

Requirements
- Java 17+
- A JDBC driver for your database

Install (Maven)
```xml
<dependency>
  <groupId>io.mindspice</groupId>
  <artifactId>simply-jdbc</artifactId>
  <version>0.3.0</version>
</dependency>
```

Create a record
```java
public record Product(int id, String name, int price) {}
```

Initialize
```java
import io.mindspice.sjbdc.SimplyJDBC;

SimplyJDBC db = new SimplyJDBC();
```

No params helper
```java
// Optional: use when there are no parameters
List<?> params = SimplyJDBC.NO_PARAMS;
```

DataSource
```java
// Example with SQLite
SQLiteDataSource ds = new SQLiteDataSource();
ds.setUrl("jdbc:sqlite:sample.db");
```

Query (positional params)
```java
String sql = "SELECT id, name, price FROM products WHERE price > ?";
SjResult<Product> result = db.query(ds, sql, List.of(100), Product.class);

result
  .onSuccess(rows -> rows.forEach(p -> System.out.println(p.name())))
  .onError(e -> System.err.println(e.getMessage()));
```

Query (named params)
```java
String sql = "SELECT id, name FROM products WHERE price > :min AND name LIKE :prefix";
SjResult<Product> result = db.query(
  ds,
  sql,
  Map.of("min", 100, "prefix", "Pro%"),
  Product.class
);
```

Query with an existing Connection
```java
try (Connection conn = ds.getConnection()) {
  var result = db.query(conn, "SELECT id, name FROM products", Product.class);
}
```

Update
```java
String sql = "UPDATE products SET price = :price WHERE id = :id";
SjResult<Integer> result = db.executeUpdate(ds, sql, Map.of("price", 120, "id", 1));
int rows = result.rows().get(0);
```

Scalar query
```java
SjResult<SjScalar<Long>> count = db.queryValue(
  ds,
  "SELECT COUNT(*) FROM products",
  SimplyJDBC.NO_PARAMS,
  Long.class
);
count.first().ifPresent(v -> System.out.println(v.isNull() ? "NULL" : v.value()));
```
