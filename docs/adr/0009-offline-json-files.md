# 0009. Offline reading with plain JSON files

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
The directory, the help resources and the sheets already read must stay available without a network. That is about 30 services and a few dozen short texts.

## Decision
The app writes the JSON it received to its private folder and reads it back when the network is missing. Health data, conversations and the profile are never written on the phone.

## Alternatives considered
- **Room (SQLite)**: the usual answer, but it means entities, DAOs and migrations for data we only read in full. Worth it if the lists grow to thousands of rows or need searching offline by content.

## Consequences
One small class (`OfflineCache`). A sheet that has expired, or that the reviewers withdrew, is not shown from the phone either. Everything is erased at logout.
