# 0008. The back-office is a web page

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
The team writes medical sheets, reads queues and fills in tables. The spec calls the back-office "a protected area of the application".

## Decision
A web page served by the API at `/backoffice/`, in plain HTML, CSS and JavaScript. It only calls the API, so the rights are checked on the server like everywhere else.

## Alternatives considered
- **Screens inside the Android app**: writing long texts on a phone is painful, and staff code would ship on patients' phones.
- **React or another framework**: one more tool to install for seven simple pages.

## Consequences
Nothing to build or install. If the teacher expects the back-office inside the Android app, this decision must be revisited: only the screens would change, not the API.
