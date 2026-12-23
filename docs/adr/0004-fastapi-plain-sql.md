# 0004. API: FastAPI with plain SQL

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
The spec wants an API, an OpenAPI document, unit tests on consent and role rules, and a hand-designed PostgreSQL schema.

## Decision
Python with FastAPI, talking to PostgreSQL through `psycopg` with parameterised SQL. The schema is one file, `db/schema.sql`.

## Alternatives considered
- **An ORM (SQLAlchemy)**: hides the SQL, which is the part being graded, and duplicates the schema in Python classes.
- **Node and Express**: fine too, but the OpenAPI document would have to be written by hand.

## Consequences
OpenAPI is generated from the code at `/docs`. We write SQL ourselves, so values must always be passed as parameters, never pasted into the query string.
