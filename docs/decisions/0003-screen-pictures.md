# Screen pictures without an emulator

- Choice: Robolectric and Roborazzi (both free and maintained) draw every screen in unit tests, and agents review
  the pictures against `docs/ui-review.md`.
- Why: pictures take about a minute, need no emulator, and cover small phone to desktop and large text.
- No stored reference pictures are compared, since they differ between computers and change with every design step.
- Measured layout problems are listed, not failed, until the ones already in the app are fixed.
