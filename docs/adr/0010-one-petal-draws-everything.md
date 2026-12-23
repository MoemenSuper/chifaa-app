# 0010. One petal draws every picture

- **Date:** 2026-12-23
- **Status:** Accepted (completes 0006)

## Context
The first version had a rose on the home page and a standard Material look everywhere else. The health chart also said the wrong thing: the more side effects, the taller the flower.

## Decision
One petal shape, written once in `Petals.java` and printed in translucent ink, draws every picture:

- **The name.** شفاء is written with five marks (three dots, one dot, a hamza) and the wild rose has five petals. On the welcome page the petals take the place of the marks (`WordView`).
- **The tiles.** Rings of petals make ten patterns inspired by Tunisian faience, one per topic (`TileDrawable`). The same topic has the same pattern in the library, the companion and the directory.
- **The garden.** Each check-in is the same flower, because what blooms is the moment taken for oneself. Each side effect is one leaf (`GardenView`).
- **The progress.** One petal opens at each sign-up step (`RoseView`).

## Alternatives considered
- **Illustrations or photos**: heavy files, one more licence to check, and hard to keep consistent.
- **Blend modes (multiply)**: closer to real printing, but the overlaps turned red and it behaves differently on old Android versions. Plain transparency is simpler.

## Consequences
No image files, sharp on every screen, and dark mode only changes the colours. The help page stays bare on purpose: nothing should compete with the words there. A new topic needs a new line in `TileDrawable`, otherwise it gets the "Daily life" pattern.
