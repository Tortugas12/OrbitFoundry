# Orbit Foundry v2 design: ring links and body rules

This extends `orbit-foundry-v1-plan.md`. Where the two differ, this document wins. Everything else in the v1 plan still
applies: no combat, ads, purchases or tile grids, a throttle floor, full refunds, and offline equal to online.

## Goal

In v1 the slot a module sat in did not matter, and the five bodies played almost the same. Now the layout of a ring is a
puzzle, and each body has its own answer.

## Ring links

A ring is closed, so every slot has two neighbors, including the first and the last. A module receives:

| Link | When | Bonus per neighbor | Mark on the ring |
|---|---|---|---|
| Supply | The neighbor produces something the module consumes | +15% output (+30% on Earth) | Arrow |
| Cooling | A Radiator Fin or Cryo Sink beside a module with at least 4 base heat | +15% cooling | Two bars |
| Matched | The same producer, power or cooling module beside it | +5% | Dot |

Rules:

- A link only ever adds. A module without links works at its v1 rate.
- Links raise **output, not input**. An earlier version also raised input, and a well-linked Hull Shipyard then ate every
  Component before any could be shipped, which stopped the Dyson Sphere completely.
- The build and swap menus show the bonus before the player commits, both for the slot and for its neighbors.
- Moving a module to another slot is free and keeps its level. If the target is occupied, the two trade places.

## Body rules

| Body | Rule |
|---|---|
| Earth | Supply links are twice as strong. |
| Moon | Shuttles carry 50% more, on top of the half-price launch fuel. |
| Mars | Dust storms cut solar power by 60% and raise Silica output by 50%. One 20-minute storm falls in every 2-hour window, at a time set by the system seed. The ring shows a countdown. |
| Asteroid Belt | Each slot has a rich vein that doubles Ore or Titanium. It lasts 2 to 5 hours for a level 1 miner at full speed, less for a faster one. It refills over 12 hours while no miner works that slot. A spent vein leaves normal output. |
| Europa | Nothing overheats, but every module draws 50% more power, and there is almost no sunlight. |

## Hints

The ring names one thing to fix, in this order: power or heat throttling, the first stage in the chain that lacks an
input, routes waiting for fuel, full storage.

## Determinism

- Storms depend only on simulation time and the system seed. They start on whole minutes of simulation time, and a tick
  uses the share of it spent in the storm.
- Vein use is stored per slot in the save. Time spent with full storage does not use up a vein.
- Offline and online results stay within 2%, including across storms and spent veins.
