# Orbit Foundry v2 design: ring links, body rules, pacing and the solar map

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

## Pacing

The v1 plan asks for one to two weeks of casual play to the first jump. The first release took 2.5 days and about 5
hours of play. Body and segment prices and the upgrade cost growth (2.5 per level, was 1.65) now meet the plan.

`CasualPlayer` in the tests plays two hours a day and is away the rest of the time. Offline progress stops after 12
hours, so one long sitting a day is slower than two shorter ones. Approximate day each step is reached:

| Sessions a day | Mars | Belt | Europa | Dyson 10% | 25% | 50% | 75% | First jump |
|---|---|---|---|---|---|---|---|---|
| 1 x 2 h | 1 | 3 | 4 | 6 | 7 | 10 | 12 | 14 |
| 2 x 1 h | 1 | 1.5 | 2.5 | 3.5 | 4.5 | 5.5 | 6.5 | 7 |
| 4 x 30 min | 0.5 | 1.3 | 2.3 | 3 | 3.8 | 5.3 | 6.5 | 7.5 |

`PacingTest` keeps the first jump within 7 to 14.5 days and every gap within 3 days.

These numbers leave Boost Shuttles out. The first one comes after 90 seconds, and the next 20 minutes after each claim.
A player who claims every one of them during the same two hours a day reaches the first jump after about 5 to 9 days.

## Breakthroughs and perks

- Shipping an outer body's resource inward unlocks seven upgrades for older bodies. The Tech panel lists each with its
  effect, route and progress. They end with the jump. Offline deliveries count, and the return summary names them.
- Each jump pays relics by progress and grants one rank of a permanent perk. The choice stays open until it is made.

## Planet view

- Slots stand on the planet's surface. Neighboring slot numbers stay near each other, and links are drawn between them.
- Sizes are in dp, so buildings and touch targets are equally large on every screen density.
- A PNG in `res/drawable` named `bld_<building>_t<1|2|3>` replaces the drawn building of that kind and tier.
- Rockets rise only for shuttles that leave the body on screen. Sparks mark the slot that was built or upgraded.
- With system animations turned off, everything on the planet stands still.

## Cloud saves

- A save that is ahead in everything wins without a question. That compares jumps, relics, play time and every perk, and
  within the same star system also breakthroughs, segments, bodies and module levels.
- Otherwise the player picks. The local side is the running game, or the copy this device uploaded earlier if that is
  ahead, as after a reinstall.

## Dyson milestones

| Built | Name | Effect |
|---|---|---|
| 10% | First Light | +50% Solar Array power |
| 25% | Power Beams | +15% output |
| 50% | Half Shell | +50% cargo per shuttle |
| 75% | Stellar Furnace | Another +25% output |

They apply to every body in the current star system and end with the jump. They need no new save data, because they
follow from the number of finished segments. They also start during offline time, and the return summary lists them.

## Solar map

- Each finished Dyson segment is one plate in front of the sun, placed from the equator to the poles. The newest glows.
- Shuttles glide between the one-second game steps, point where they are going and leave a fading trail.
- A ring spreads from the target when cargo lands. Offline landings and jumps show none.
- Only the traffic layer redraws on every frame, and only while the map is open. With system animations turned off it
  updates once a second.

## Hints

The ring names one thing to fix, in this order: power or heat throttling, the first stage in the chain that lacks an
input, routes waiting for fuel, full storage.

## Determinism

- Storms depend only on simulation time and the system seed. They start on whole minutes of simulation time, and a tick
  uses the share of it spent in the storm.
- Vein use is stored per slot in the save. Time spent with full storage does not use up a vein.
- Offline and online results stay within 2%, including across storms and spent veins.
