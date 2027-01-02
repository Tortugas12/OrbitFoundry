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
5. **Home.** The first factory is as you left it, see [the ending](#the-ending).

The game never punishes. A poor setup runs slowly, nothing breaks, and being away never costs anything. Factories work at
a quarter of their speed while the player is away, for up to 12 hours.

### What comes next

1. Balance of Earth and the Moon
2. The rest of the solar system, through the Dyson Sphere
3. Balance again
4. The three universes, one at a time
5. Balance again
6. The ending
7. Difficulty settings and challenge modes

### The ending

1. You come home, and Earth is a shock: small, worn and exactly as you left it.
2. Everything you know now works here too. You raise the old factory building by building until it is on par with the
   last world. It ends up new and handsome, but still in Earth's own colors.
3. Then the rest of the home solar system: Moon, Mars, Belt and Europa, each upgraded the same way, because the upgraded
   Dyson Sphere needs all of them. The first one was flawed, which is what caused the accident.
4. You build it again, right this time. With it you finally work out how to travel to the universe you choose. You did
   it.
5. Then a distress call comes in. That is where later expansions begin.

The buildings tell the same story on the way: Earth looks old and used, and each world after it cleaner and finer.

## What exists now (the whole home solar system)

| Step | Content | State |
|---|---|---|
| 1 | New rules, new Earth, new screen | **Done** |
| 2 | Living scene, thermometers, shuttles, projects, evolutions, first launch, satellite | **Done** |
| 3 | The Moon: day and night, batteries, fusion, shipping, the flight there | **Done** |
| 4 | Mars: dust storms, Silica, Wind Turbines, Robot Hubs | **Done** |
| 5 | The Belt: rocks that run low, Titanium, Reclaimers | **Done** |
| 6 | Europa: drills that freeze, Cryo-Ice, Superconductors | **Done** |
| 7 | The Dyson Sphere: six parts, and the end of the home solar system for now | **Done** |

Switching the sphere on ends with "To be continued". Nothing is taken away, and all worlds carry on. The first strange
universe follows.

### Districts

A planet has 3 or 4 districts. Any building may stand anywhere.

| Earth | Pads | Fits | Price |
|---|---|---|---|
| Quarry | 4 | Ore Extractor | open from the start |
| Foundry Row | 5 | Smelter, Fab, Shipyard | 150 Alloys |
| Power Ridge | 4 | Solar Array, Radiator Fin | 1,000 Alloys, 300 Components |
| Spaceport | 3 | Refinery, Launch Pad | 2,500 Components, 500 Hulls |

- A building that **fits** makes 25% more.
- Buildings in one district **feed each other**: +15% (Earth +30%) for each input made there. It counts once per input.
- Both bonuses only ever raise output, never what a building uses.
- **Power** is shared by the whole planet. **Heat** stays in its district, and each has some free cooling.
- Heat slows everything in a district, solar panels too.
- The Power Ridge is windy: 30% of the cooling made there also reaches every other district. So its four pads are as
  good for cooling as for power.
- Speed is the lower of power and cooling, and never less than 25%.

### Levels

- 25 levels. Each costs 1.5 times the one before and adds 20% of the first level's output.
- Output jumps by half at levels 5 and 10 and doubles at 20. What a building uses, its power and its heat grow by the
  same factor, so power and cooling matter as much at level 20 as at level 1.
- From level 6 on an upgrade also takes Components, and from level 9 Hulls.
- Moving is free. Swapping and dismantling give back everything that was spent.

### The common silo and the conveyors

`CommonSilo.kt`, `BeltPlan.kt`. Every planet has one silo, in the middle of its districts. It can be upgraded but not
moved or taken down, and there are no others.

- It starts with 100,000 of space, half for Ore and half for Alloys, and grows by 30% per level.
- The player splits the space with sliders, at any time and for free. A resource made for the first time starts with
  none. Giving a resource less space than it has in stock loses the rest, and the game asks before that happens.
- A building whose product has no room waits and uses nothing. Nothing is ever wasted.
- At level 5 it becomes a Deep Vault (more space) or a Quick Depot (some space, bigger supplies).
- Within a district makers feed users directly (`GoodsFlows.kt`). Only what is left over rides on to the silo, and only
  what is missing comes from it. Between districts goods pass through the silo, even without any space of their own.
- A factory without room for its product makes just what the next one takes.
- All of the silo always belongs to someone: raising one slider takes empty space from the others first. Changes are a
  draft until they are confirmed. A loss above the limit in the settings asks once more.
- The game lays the conveyors itself: one main belt per district and a short branch per building, with one lane each way.
  Turns are curves. A sorter stands only where three or four belts meet, with an open front if a belt comes out there.
- `BeltTraffic.kt` sends goods as often as they are really made and used. In a big factory one picture stands for many.

A resource gets some space by itself the first time something can make it or bring it (`StoragePlanner.withRoomFor`). It
comes from space nobody needs, and from everyone only where there is too little of that. No goods are lost.

### The Moon

- **Night:** an hour of light, then an hour of dark (`Nights.kt`), in game time, so it goes on while the player is away.
  Solar makes nothing in the dark. The factory slows down to its floor and nothing breaks.
- **Several good answers:** Battery Banks, the two always sunny pads on Bright Ridge, versions that need little power, or
  slow nights. `MoonTest` keeps them close to each other.
- The Moon has its own silo and its own split. The first lander brings a small kit and a Solar Array (`Landing.kt`).
- **Shipping** (`Shipping.kt`, `LandingPads.kt`, `ShipmentActions.kt`, `MissionPlanner.kt`): all resource transfers are
  requested from the Solar System screen. Tapping any unlocked planet and choosing **Request resources** lets the player
  pick a source planet and an **idle** Launch Pad (busy pads are shown disabled so ships cannot be double-booked),
  select any single or mixed resource quantities (`1 trip`, `2 trips`, `5 trips`, or custom), and see an estimated total
  mission time before starting. Conveyors connect each Launch Pad to its district network and load cargo and launch fuel
  per second while the ship is parked on the pad. When full, the ship lifts off leaving an empty pad (receiving no
  resources until it returns), flies to the destination with travel time scaled by orbital distance and shortened by
  major Launch Pad milestone levels (`5`, `10`, `20`), and lands on the destination planet's built-in **Landing Pad**
  beside the Common Silo (one berth per planet; additional arriving ships wait in orbit until the berth clears). A
  dedicated short conveyor unloads cargo into the Common Silo over time (~60 s for a full load at normal power, scaled
  by the destination's power ratio with a 25% floor). If the silo runs out of space for a resource, the ship unloads
  whatever fits first and then waits on the Landing Pad with a **Silo full** warning (and a shortcut to adjust silo
  space) so nothing is ever lost. Once empty, the visiting ship lifts off from the Landing Pad—keeping its origin
  planet's ship sprite throughout the round trip—and returns home. On the Solar System map, cargo ships fly smoothly at
  satellite scale along a dotted flight path. Missions continue automatically until all requested supplies are
  delivered, then stop. Cancelling a mission refunds loaded cargo and fuel on the pad and lets an in-flight ship finish
  delivering and return home before clearing.
- **Fusion:** Helium-3 shipped home finishes the project. A Solar Array then converts into a Fusion Reactor and keeps its
  level. It burns Helium-3, and still makes a little without.
- Every change between two worlds is flown: a liftoff, the way through space, a landing. The first trip to a world is
  longer and ends with a celebration. It can always be skipped.

### Levels above 10

`Modernization.kt`. Every world begins at level 1, with better machines than the one before. From level 11 on an upgrade
also takes the material of a newer world, for buildings and the silo alike. The first upgrade of each kind rebuilds the
building, and from then on it looks like its counterpart there.

The whole solar system:

| World | 11–14 | 15–18 | 19–22 | 23–25 |
|---|---|---|---|---|
| Earth | Helium-3 (Moon) | Silica (Mars) | Titanium (Belt) | Cryo-Ice (Europa) |
| Moon | Silica | Titanium | Cryo-Ice | Cryo-Ice |
| Mars | Titanium | Cryo-Ice | Cryo-Ice | Cryo-Ice |
| Belt | Cryo-Ice | Cryo-Ice | Cryo-Ice | Cryo-Ice |

The panel says which world a level waits for. Europa is the newest world, so nothing limits it. Each new world also
brings machines that are useful on the older ones.

### Mars

| District | Pads | Fits |
|---|---|---|
| Dunes | 4 | Ore Extractor, Silica Sifter |
| Canyon | 5 | Factories, Robot Hub |
| Windy Rim | 3 | Power and cooling. 30% of the cooling made there reaches the other districts |
| Red Port | 3 | Refinery, Launch Pad |

- **Dust storms** (`Weather.kt`): one storm of 40 minutes in every 2 hours, in game time. The first comes late. In a
  storm there is little sun and no ship can fly, but the wind drives turbines, cools everything and brings Silica.
  Nothing ever breaks.
- **Silica Sifter:** a little Silica in calm air, a lot in a storm.
- **Wind Turbine:** power by day and night, and a little cooling. Steady on Earth, weak on Mars except in a storm, and of
  no use on the airless Moon. The Mars landing brings it.
- **Robot Hub:** helps every factory in its district to make more. A second one in reach adds nothing. For every world.
- **Weather mast:** a project on Mars. It announces storms and brings a quarter more Silica in each of them.
- `MarsTest` keeps several ways through a storm close to each other.

### The Belt

| District | Pads | Fits | Price |
|---|---|---|---|
| Near Rocks | 5 | Ore Extractor, Titanium Miner | open from the start |
| Anchor Yard | 4 | Factories | 1,500 Alloys, 400 Components |
| Belt Dock | 4 | Refinery, Launch Pad, power, Radiator Fin | 7,000 Alloys, 400 Titanium |
| Far Rocks | 4 | Ore Extractor, Titanium Miner | 9,000 Components, 1,500 Titanium |

- **Rocks that run low** (`Deposits.kt`): every pad of the two rock districts holds a rock. Miners work at 140% on a new
  one and at 60% on an empty one, and off the rocks too. A rock lasts an hour of full work, whatever the level.
- Once nobody digs in a rock, a new one drifts in within 30 minutes. Moving is free, so a miner can hop between rocks.
  Whoever leaves the miners where they are still has a factory that runs.
- **Titanium Miner:** only in the Belt. Titanium is for levels 19 and up on Earth, 15 on the Moon and 11 on Mars.
- **Reclaimer:** factories in its district need a quarter less of everything. A second one in reach adds nothing. For
  every world.
- **Prospector probe:** a project in the Belt. New rocks drift in twice as fast.
- There is no ground and no day: the districts are rocks that float among the stars.
- With more than three worlds they share one tab, which opens a list. The number keys still work.
- `BeltTest` keeps several ways to run the Belt close to each other.

### Europa

| District | Pads | Fits | Ground |
|---|---|---|---|
| Ice Field | 5 | Ore Extractor, Ice Drill | Ice |
| Pale Ridge | 4 | Factories, Robot Hub, Reclaimer, Superconductor | Ice |
| Rock Rift | 4 | Power, Radiator Fin, Ice Drill | Rock |
| Ice Harbor | 3 | Refinery, Launch Pad | Ice |

- **The ice** (`Ice.kt`) cools every building that stands on it, the bigger the more. A district is therefore as warm as
  its buildings are on average, and levels change little about that. Above 32 °F the ice thins and the usual heat slows
  everything down.
- **Drills freeze.** Below half of a district's warmth they slow down, to 40% at worst. So a drill likes a hot factory
  beside it, and the hot versions are suddenly the good ones. Other buildings don't mind the cold.
- **Ice Drill:** only on Europa. Cryo-Ice is for levels 23 and up on Earth, 19 on the Moon, 15 on Mars and 11 in the Belt.
- **Superconductor:** every other building in its district runs on about a third less power. A second one in reach adds
  nothing. For every world.
- **Submarine:** a project on Europa. It finds warm springs, and drills then freeze much later.
- The thermometers show a zone with a cold end only where a drill stands. A snowflake marks a district where one freezes.
- `EuropaTest` keeps the sorted and the mixed way to build apart, and checks that the hint for frozen drills works.

### The Dyson Sphere

`DysonSphere.kt` and `DysonStation.kt`. After Superconduction on Europa, Earth unlocks the starter **Solar Construction Station** mission (`DYSON_STATION_DEPLOY`). Launching it deploys an orbital construction yard beside the Sun. All six parts require materials from all five worlds shipped by cargo rocket to the Station's docking berths and Vault, build one at a time over real time (counting down offline), and activate their empire-wide perks only after each part's deployment cinematic finishes (auto-playing on open if a part finished while away).

| Part | Build Time | After | Empire-Wide Perk |
|---|---|---|---|
| Foundation ring | 30 min | Solar Construction Station | +25% Mining & Extraction |
| Power collector | 45 min | Foundation ring | +35% Power Generation |
| Mirror sail | 1 hour | Foundation ring | +25% Smelting & Crafting |
| Cooling ring | 1 hour 15 min | Foundation ring | -25% Building Power Demand |
| Control station | 2 hours | All three of the above | +40% Cargo Ship Speed & Capacity |
| Sphere core | 3 hours | Control station | Dyson Overdrive: +100% Power & +25% All Output |

- All six layers assemble concentrically around the Sun in a cohesive dark obsidian-titanium, gold, and cyan megastructure (no sudden shape swap on part 6).
- On the Solar System map, the Solar Construction Station orbits beside the Sun; tapping it lets you **Travel to Station** (dock there) or **Request resources** from any of the five worlds.
- Completing the Sphere Core triggers an interactive **Ignite Dyson Sphere** 3-act finale (Triumph → Overload Surge → Alien Rift cliffhanger foreshadowing Heavy, Dim, and Fever worlds), replayable anytime from the Station.

### Ideas and projects

`Projects.kt`. Doing things gives the crew ideas, an idea becomes a project, and a project takes 2 to 4 deliveries. It
takes shape on the horizon. Ideas that haven't come yet are silhouettes with a clue in Research.

| Project | The idea comes from | Leads to |
|---|---|---|
| Better drilling | An extractor at level 3 and a hot district or 30 MW to spare, or an extractor at level 5 | Versions for Ore Extractors |
| Engine test stand | The Spaceport and 400 Fuel | The first engine test |
| Test rocket | The engine test | The first launch. It falls short half the time, and the next try always works |
| Satellite | The test rocket | The Solar System |
| Moon landing | The satellite and Hulls in stock | The Moon |
| Mars landing | Fusion | Mars and Wind Turbines |
| Weather mast | The first storm | A forecast, more Silica in storms |
| Robotics | The first Silica | Robot Hubs |
| Belt landing | Robotics | The Belt and Titanium Miners |
| Prospector probe | A rock that is half empty | New rocks in half the time |
| Recycling | The first Titanium | Reclaimers |
| Europa landing | Recycling | Europa and Ice Drills |
| Submarine | A drill that stood in the cold | Drills that freeze later |
| Superconductors | The first Cryo-Ice | Superconductors |
| Solar Construction Station | Superconductors | Orbital Dyson Station beside the Sun |
| The six parts of the Dyson Sphere | Built at the Solar Construction Station | Six unique empire-wide perks (see above) |

Ideas follow from what the player has, so they can come late but can't be missed. They may come while the player is
away. Deliveries, launches and choices are always the player's.

### Versions and specialties

`Evolutions.kt`. At level 5 a building picks one of two versions, for factories hot on little power or cool on a lot. At
level 10 it picks a specialty.

- The fee is a quarter of what the building costs up to that level. It is the same whenever the choice is made, so
  rebuilding never saves anything, and it is never refunded.
- Changing costs the fee again and 10 minutes at a standstill.
- A choice that waits never blocks an upgrade. `BalanceTest` holds every pair to this: neither option is simply
  bigger, and each one wins somewhere.

| Building | First specialty | Second specialty |
|---|---|---|
| Ore Extractor, Helium-3 Harvester | Half as much again, more power, twice the heat | Less, with Alloys or Ore on the side |
| Smelter, Fab | Half as much again for 80% more input and more power | The same from half the input |
| Hull Shipyard | Half as much again for 80% more input and more power | Projects cost 20% less, 30% fewer Hulls |
| Fuel Refinery | 60% more Fuel for more power | Little Fuel, and power like a Solar Array |
| Solar, Fusion | 20% more power all the time | Overdrive reaches every district |
| Radiator | 40% more cooling at home | Less at home, 40% of it in every other district |
| Launch Pad | Big ships that save Fuel | Quick ships that carry more in the same time |
| Battery | Holds 60% more | Makes a little power of its own |

### Overdrive

One district makes twice as much for 30 seconds and gives off half as much heat again. The next push can start 90
seconds after the last one did. With a Reserve it reaches every district, and each further Reserve adds 5 seconds. The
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
- The goal pill shows a problem if its fix can be paid now or a product has no space, and otherwise the next goal. It never shows a time.

### The screen

- The scene fills the window. A panel opens only for a selected pad or district: beside the scene from 600 dp, below it
  on phones.
- A tap on empty space closes the open menu: beside a panel or beside a card such as Settings. A district's sign still
  opens it then. Every menu and tab has a back arrow, which goes one step back like Esc and the back gesture: to the
  menu it was opened from, or else it closes.
- The game draws the ground and the pads itself (`core-ui/.../scene`), so they fit every window. The camera cannot show
  past the edge of the scene.
- On Earth one hour of play is one day (`GameClock`). The sky, the light and the lamps follow it in every theme, and a
  sign on the horizon shows the day and the time. It is for looks only: nothing in the factory depends on it. Like the
  factory, the clock runs on for up to 12 hours while the player is away.
- Lamps bring back the daylight colors of a building instead of laying a glow over it, so the pictures stay sharp at
  night. A building that stands still is darker than one at work.
- Every object is a picture (`JourneyArt`, `BuildingSprites`, `SceneArt`). Only the landscape and what moves, such as
  flames, smoke and sparks, is drawn in code. A project's picture fills up from the ground with each delivery.
- The top bar shows power made and needed, in words and as a bar: filled up to what is made, with a pointer at what is
  needed. What is missing is hatched. The scale grows in steps (100, 250, 500 MW and so on). Cards show where both
  would move.
- Every unlocked resource has a small bar at the top that shows how full its space is. Tapping it opens the silo.
- The build list shows what belongs in the district first, under its own heading with the bonus. Everything else follows
  and can be built just the same. "Helps your goal" marks what the goal pill asks for.
- Each open district has a thermometer on its sign and in the panel, in °F or °C. One warning per hot district.
- Buildings move only while they work, and so do the conveyors.
- The panel of a building says what it makes and uses right now, and how much it heats or cools its district.
  An upgrade, a version or a swap shows the old number in grey and the new one in green if it is better, red if not.
- Dismantling first shows what the whole planet does without the building, in the same way, and what comes back for it
  (`RemovalReport`). The bars at the top of the panel show it too.
- Drones fly in to weld when something is built or upgraded.
- Every resource has one color everywhere, and its own shape.
- A supply shuttle flies by every 4 to 7 minutes while the game is open. Catching it gives a small extra. Missing it
  costs nothing.
- Text and buttons are 30% larger on tablets and can be set to Small, Medium or Large. With reduced motion on the
  device, everything stands still.
- Touch: tap, drag, pinch. Mouse: click, right-click to upgrade, wheel to zoom, hover for names. Keyboard: Tab, arrows
  and Enter to pick, Space for Overdrive, C to catch the shuttle, Esc to step back.
- The Solar System map fills the screen and can be dragged and zoomed. Worlds move along their orbits with the game's
  time (`SkyMap.kt`), and outbound/returning cargo ships fly along dashed curves (`SkyFlight`). Tapping any world opens
  a **Planet Popup** (`PlanetPopup.kt`) showing its power, district temperatures/weather, stock and per-second
  production rates, active/incoming ships, **View planet** (for the current world) or **Travel here** (for other
  worlds), and **Request resources** (or its landing project if not yet reached). A **Missions** button on the Solar
  System map opens the **Supply Missions** overview (`MissionsDialog.kt`) with `% complete`, overall time estimate,
  individual ship status and time remaining, and **Cancel mission**.
- The crew flies the rocket and the lander of the farthest world it has reached, on every trip and wherever it stands.
  Cargo ships sit parked on empty Launch Pad sprites when idle, load via conveyors, leave the pad empty during round-trip
  flights, and land back on their pad on return. Buildings and belt sorters are Y-sorted back-to-front so upper
  buildings never cover sorters below them.
- Top bar: row 1 shows power, the current planet's name (shown from the start of the game), Solar System and Research
  once unlocked (keys `1` to `3`), Overdrive, and Settings; row 2 is a dedicated resource strip so chips never overlap
  or clip on windowed desktop. Changing planets is done through the Solar System screen.

### Saves

- Schema 3. Knowledge is stored apart from each universe, and a universe you left waits as it was.
- A save from before version 3 can't be continued. The game says so once and starts fresh, and replaces the old cloud
  save.
- A save from a newer app is never written over, on the device or in the cloud.

### Cheat codes

`CheatCodes.kt`, typed into the settings. For play testing: a new world or feature gets a code when it is built.

| Code | What happens |
|---|---|
| `SPACEPORT` | All of Earth is open and built at level 10, with the way to space still ahead |
| `LIFTOFF` | The same, and the Moon rocket stands ready to launch |
| `MOON` | The crew lands on the Moon |
| `FUSION` | The same, and Fusion Reactors can be built |
| `MARS` | The crew lands on Mars |
| `ROBOTS` | The same, and Robot Hubs can be built |
| `BELT` | The crew lands in the Belt |
| `RECLAIMERS` | The same, and Reclaimers can be built |
| `EUROPA` | The crew lands on Europa |
| `SUPERCONDUCTORS` | The same, and Superconductors can be built |
| `DYSON` | Europa is built up as well, and the Solar Construction Station can be deployed |
| `STATION` | Solar Construction Station is deployed with all five worlds ready to ship |
| `RING`, `COLLECTOR`, `SAIL`, `COOLING`, `CONTROL`, `CORE` | Prepares that Dyson Sphere part ready to deploy at the Station (bonus turns on after the cinematic) |
| `SPHERE` | Five parts are at the Sun, and the Sphere Core is ready to install and ignite |
| `LEVEL 1` to `LEVEL 25` | Every building and silo is at this level |
| `FILL` | Every silo is full |
| `HOUR` | One hour goes by at full speed |

Codes belong to the standard game only. Difficulty settings and challenge modes, once they exist, must not accept them.

## Pacing

`PacingTest` plays five days with simulated players of different styles and habits. Counted in minutes of actual play:

| Moment | Planned |
|---|---|
| Foundry Row opens | 6–28 |
| First building at level 5 | 12–60 |
| Power Ridge opens | 25–120 |
| Spaceport opens | 25–150 |

The satellite is up on the second or third day. Every
play style gets every idea and reaches the Moon.

The Moon takes 6 to 8 hours of a running factory for players who raise everything. Hours away count
for a quarter. On the way there are never more than 50 minutes without anything to build, raise or deliver.

Until the satellite something new happens at least every 50 minutes, and nobody has everything at level 25 after five days.
