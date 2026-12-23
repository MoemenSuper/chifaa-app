# 0005. Multiple-choice fields: association tables

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
Treatments, side effects, service languages, unmet needs and support sources can each hold several values. The spec allows an array column or an association table and asks us to justify the choice.

## Decision
One association table per field, with the primary key (parent key, value).

## Alternatives considered
- **Array column (`TEXT[]`)**: one table less, but it accepts duplicates, and checking or counting each value is harder.

## Consequences
The primary key forbids duplicates, a `CHECK` validates each value, and counting is a normal `GROUP BY`. Saving a form means replacing several rows in one transaction.
