# Introduction

SimplyJDBC is a small Java 17+ library that maps SQL result sets into Java records.
It keeps SQL explicit and avoids ORM behavior while removing JDBC boilerplate.

Goals
- Keep SQL first and transparent.
- Use records for immutable data mapping.
- Avoid session state, lazy loading, or hidden SQL.
- Keep runtime dependencies at zero.

What it provides
- Record mapping from ResultSet columns.
- Named parameters with list expansion.
- A result wrapper (SjResult) instead of checked SQLExceptions.
- Simple hooks for SQL logging.

What it does not do
- It does not generate SQL.
- It does not manage connection pools.
- It does not manage transactions.
- It does not cache PreparedStatements.

Design notes
- Mapping is reflection-based and cached per record type.
- Named SQL templates are cached per SQL string.
- The API is intentionally small and explicit.

Next
Read Getting Started for setup and the first query, then Mapping for details on columns and coercion.
