# 0001. We record decisions as ADRs

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
We are three students on one repo. In two months nobody will remember why we chose one database layout over another, and the teacher will ask.

## Decision
Every decision that is hard to undo gets one short file in `docs/adr/`. Everything else goes in `docs/PROGRESS.md`.

## Alternatives considered
- **Only commit messages**: they say what changed, not what we rejected.
- **One big design document**: it goes stale and nobody edits it.

## Consequences
Five minutes of writing per decision. In exchange, each choice can be explained at the defence.
