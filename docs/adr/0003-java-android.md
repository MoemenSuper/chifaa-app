# 0003. Mobile app: native Android in Java

- **Date:** 2026-12-23
- **Status:** Accepted

## Context
Android is mandatory, iOS is a bonus. Our mobile course is taught in Java, and each of us must be able to explain the code.

## Decision
A native Android app in Java: XML layouts, Activities and Fragments, Material Components.

## Alternatives considered
- **Kotlin with Jetpack Compose**: more recent, but not what we are taught, and Compose cannot be used from Java.
- **Flutter**: gives iOS too, but in Dart, and nobody can build iOS without a Mac.

## Consequences
Everyone can read the code. Right-to-left, accessibility and biometrics come from the platform. Java is more verbose than Kotlin, and the iOS bonus is given up.
