# Transactions

SimplyJDBC does not manage transactions. Use a JDBC Connection and standard JDBC patterns.

Manual transaction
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

Notes
- When you pass a Connection, SimplyJDBC does not close it.
- You can set isolation level or savepoints on the Connection as usual.
- Best practice: always call rollback in the catch block before rethrowing.

Spring
If you use Spring transactions, obtain the transactional connection via DataSourceUtils and pass it in. Do not close it manually.
