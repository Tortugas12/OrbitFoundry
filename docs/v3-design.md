# Orbit Foundry v3 — design

This document wins over `orbit-foundry-v1-plan.md` and `docs/v2-design.md` wherever they differ. The rules in
`AGENTS.md` still apply.

## The journey

You start on Earth with no way into space. You build up to the Moon, ship what you find there home, and use it to
invent what the next world needs. The last step is a Dyson Sphere. Switching it on throws you into another universe,
where you keep everything you know but some of your old answers stop working.

1. **Grounded.** Earth only. The Moon hangs in the sky, out of reach.
2. **Outward.** Moon, Mars, Belt, Europa. Each has its own signature system and leads to one technology.
3. **The accident.** The Dyson Sphere. You keep knowledge, not factories.
4. **Heavy, Dim and Fever.** Three universes, each with one changed rule and another sphere.
5. **Home.** The first factory is as you left it. More universes may follow as rescue signals.

The game never punishes. A poor setup runs slowly, nothing breaks, and being away never costs anything.

## What exists now (Milestone 1, steps 1 and 2: Earth, up to the first landing)

| Step | Content | State |
|---|---|---|
| 1 | New rules, new Earth, new screen | **Done** |
| 2 | Living scene, thermometers, shuttles, projects, evolutions, first launch, satellite | **Done** |
| 3 | The Moon: day and night, batteries, fusion, shipping | Next |

Until step 3 is done the app ends on Earth, so it should not go out as a store release.

### Districts

A planet has 3 or 4 districts. Any building may stand anywhere.

| Earth | Pads | Fits | Price |
|---|---|---|---|
| Quarry | 4 | Ore Extractor | open from the start |
| Foundry Row | 5 | Smelter, Fab, Shipyard | 250 Alloys |
| Power Ridge | 4 | Solar Array | 2,000 Alloys, 700 Components |
| Spaceport | 3 | Refinery, Silo, Launch Pad | 4,000 Components, 900 Hulls |

- A building that **fits** makes 25% more.
- Buildings in one district **feed each other**: +15% (Earth +30%) for each input made there. It counts once per input.
- Both bonuses only ever raise output, never what a building uses.
- **Power** is shared by the whole planet. **Heat** stays in its district, and each has some free cooling.
- Speed is the lower of power and cooling, and never less than 25%.

### Levels

- 25 levels. Each costs 1.5 times the one before and adds 20% of the first level's output.
- Output jumps by half at levels 5 and 10 and doubles at 20.
- Moving is free. Swapping and dismantling give back everything that was spent.

### Ideas and projects

`Projects.kt`. Doing things gives the crew ideas, an idea becomes a project, and a project takes 2 to 4 deliveries. It
takes shape on the horizon. Ideas that haven't come yet are silhouettes with a clue in Research.

| Project | The idea comes from | Leads to |
|---|---|---|
| Better drilling | An extractor at level 3 and a hot district or 30 MW to spare, or an extractor at level 5 | Versions for Ore Extractors |
| Engine test stand | The Spaceport and 400 Fuel | The first engine test |
| Test rocket | The engine test | The first launch. It falls short half the time, and the next try always works |
| Satellite | The test rocket | The Solar System |
| Moon landing | The satellite and Hulls in stock | Step 3 |

Ideas follow from what the player has, so they can come late but can't be missed. They may come while the player is
away. Deliveries, launches and choices are always the player's.

### Versions and specialties

`Evolutions.kt`. At level 5 a building picks one of two versions, for factories hot on little power or cool on a lot. At
level 10 it picks a specialty.

- The fee is a quarter of what the building costs up to that level. It is the same whenever the choice is made, so
  rebuilding never saves anything, and it is never refunded.
- Changing costs the fee again and 10 minutes at a standstill.
- A choice that waits never blocks an upgrade. Neither version is best everywhere (`EvolutionTest`).

### Overdrive

One district makes twice as much for 30 seconds and gives off half as much heat again, then 90 seconds of rest. The
button at the top picks the selected district, or else the one that gets the most out of it.

### The crew

Dot the engineer, Ellis the scientist and Juno the pilot say one line about each big moment. Lines go away by
themselves, can be read again, and can be turned off.

### Running out is never a dead end

Factories leave enough stock in place to afford the next level of whatever makes it, and of power and cooling
(`BuilderReserve.kt`). A shortage can therefore always be built out of.

### Honest numbers and advice

- Every button shows what it would really change. `ActionPreview.kt` carries the action out on a copy of the game.
- The bar at the top shows how fast stock really changes, with shortages and full storage counted in.
- `BottleneckAdvisor.kt` only suggests what the rules allow right now, and never trades one shortage for another.
- The goal pill shows a problem if its fix can be paid now, and otherwise the next goal. It never shows a time.

### The screen

- The scene fills the window. A panel opens only for a selected pad or district: beside the scene from 600 dp, below it
  on phones.
- The game draws the ground and the pads itself (`core-ui/.../scene`), so they fit every window. The camera cannot show
  past the edge of the scene.
- The top bar shows **spare** power in MW. Every card shows by how much it will change.
- Each open district has a thermometer on its sign and in the panel, in °F or °C. One warning per hot district.
- Buildings move only while they work. Small drones carry goods between them; those of the selected one stand out.
- A supply shuttle flies by every 4 to 7 minutes while the game is open. Catching it gives a small extra. Missing it
  costs nothing.
- Text and buttons are 30% larger on tablets and can be set to Small, Medium or Large. With reduced motion on the
  device, everything stands still.
- Touch: tap, drag, pinch. Mouse: click, right-click to upgrade, wheel to zoom, hover for names. Keyboard: Tab, arrows
  and Enter to pick, Space for Overdrive, C to catch the shuttle, Esc to step back.
- Tabs: Factory, Solar System, Research, or keys 1 to 3. Each appears once there is something in it.

### Saves

- Schema 3. Knowledge is stored apart from each universe, and a universe you left waits as it was.
- A save from before version 3 can't be continued. The game says so once and starts fresh, and replaces the old cloud
  save.
- A save from a newer app is never written over, on the device or in the cloud.

## Pacing

`PacingTest` plays five days with simulated players of different styles and habits. Counted in minutes of actual play:

| Moment | Planned |
|---|---|
| Foundry Row opens | 6–20 |
| First building at level 5 | 12–60 |
| Power Ridge opens | 25–120 |
| Spaceport opens | 25–150 |

The satellite is up around the end of the first day, on the second to fourth day for players who stay at level 6. Every
play style gets every idea and reaches the Moon.

Until the satellite something new happens at least every 45 minutes, and nobody has everything at level 25 after five days.
