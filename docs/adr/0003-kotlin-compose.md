# 0003. Mobile app: Kotlin and Jetpack Compose

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
Android is mandatory, iOS is a bonus. The app needs right-to-left Arabic, screen reader labels, adjustable text size and an app lock.

## Decision
A native Android app in Kotlin with Jetpack Compose.

## Alternatives considered
- **Flutter**: gives iOS too, but nobody can build or test iOS without a Mac, and it is one more SDK to install.
- **React Native**: same iOS remark, and native builds are fragile on Windows when the path contains spaces.

## Consequences
Right-to-left, accessibility and biometrics come from the platform. The iOS bonus is given up.
