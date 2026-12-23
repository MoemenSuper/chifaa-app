# 0007. Access rules live in one place, and refuse by default

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
Health data must never be read without the health consent, and each staff role sees only what it needs. One forgotten check in one endpoint would break this.

## Decision
Each endpoint carries an annotation (`@Access.Public`, `@Access.User`, `@Access.Staff`). `AccessInterceptor` runs before every request and applies it, reading consents and roles from the database each time. An endpoint without an annotation is refused.

## Alternatives considered
- **A check written inside each method**: easy to forget, impossible to test as a whole.
- **Spring Security**: does the same and much more, but its configuration is hard to explain and consents would still need custom code.
- **PostgreSQL row-level security**: stronger, but moves the logic where the team has the least experience.

## Consequences
A withdrawn consent or a disabled account applies to the very next request. The cost is one or two small queries per request. A test lists every endpoint and fails if one has no rule.
