# 0004. API: Spring Boot with plain SQL

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
The spec wants an API, an OpenAPI document, unit tests on consent and role rules, and a hand-designed PostgreSQL schema. The mobile app is in Java.

## Decision
Spring Boot in Java, talking to PostgreSQL through `JdbcClient` with parameterised SQL. The schema is one file, `db/schema.sql`.

## Alternatives considered
- **JPA / Hibernate**: hides the SQL, which is the part being graded, and duplicates the schema in entity classes.
- **Python with FastAPI**: less code, but a second language for the team to learn.

## Consequences
One language for the app and the API. OpenAPI is generated from the code. We write SQL ourselves, so values must always be passed as parameters, never pasted into the query string.
