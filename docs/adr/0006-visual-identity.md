# 0006. Visual identity: the wild rose of Zaghouan

- **Date:** 2026-12-23
- **Status:** Accepted, completed by 0010

## Context
The app talks to women who are ill, in French and in Arabic. It must feel warm without being childish, avoid the clichés of the subject (ribbon, hospital blue), and stay readable for tired eyes.

## Decision
The *nesri*, the wild rose grown in Zaghouan, is the only ornament, and it carries information: its five petals show the five sign-up steps and the rating from 1 to 5, and check-ins are drawn as stems. Pinks go from pale petal to deep wine; green is kept for "verified". Titles use Aref Ruqaa, a typeface based on everyday Arabic handwriting whose Latin letters match. Text uses Readex Pro, designed for easy reading in both scripts.

## Alternatives considered
- **Default Material look**: quick, but the same as every other app.
- **Two fonts per language**: the French and Arabic screens would look like two products.

## Consequences
All colours are named in one file, with a dark version for use at night. Every text and background pair must keep a contrast of at least 4.5:1. Both fonts are under the SIL Open Font License and ship with their licence text.
