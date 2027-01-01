# Art list for Milestone 1

The game runs without any of these. Until a picture arrives it uses a stand-in. Swapping one in takes a small code change
each, so it is enough to send the files.

## Style for every picture

Add this to each prompt:

> Isometric 3D game asset, clean rounded shapes, soft studio light from the upper left, friendly industrial design,
> cream-white panels, slate-blue metal, small glowing orange details, no text, no logos, no people.

### The look of each world

The pictures tell how far the crew has come. Earth is the humble beginning, and every world after it looks nicer.

| World | Look | Words for the prompt |
|---|---|---|
| Earth | Old and a little beat up | cream-white panels with faded paint, slate-blue metal, visible rivets, light rust and scuffs, dark hand-painted outlines, small glowing orange details |
| Moon | Newer, still practical | clean white panels, light grey metal, fewer rivets, light dust, small glowing cyan details |
| Mars, Belt, Europa | Finer with each world | smooth panels, few seams, no rust, more light from within |
| Dyson Sphere and other universes | The best there is | seamless curves, polished surfaces, glowing lines |
| **Earth again, at the end** | The same buildings, brand new | cream-white and slate-blue as before, but polished, seamless and glowing softly in orange, no rust, no rivets |

- **Buildings:** PNG with a transparent background, at least 768 × 768 (the game uses 384 × 384). One building on an eight-sided base, seen from the same
  angle as the present ones. The base touches the bottom edge of the picture, with a small margin at the sides.
- **Check for leftovers:** gaps inside a building must be see-through too.
- Send the files in any way you like. File names go in `core-ui/src/main/res/drawable-nodpi/`.

## 1. Done

All Earth buildings, the common silo, the conveyors, the resources, the supply ships and the builder drone are in the
game. The originals are in `art/part-c/`. Add this to the end of every building prompt, it worked well for them:

> One building on an eight-sided slate-blue base, whole building in view, centered, square image, transparent background
> including gaps inside the building, no ground, no shadow outside the base.

## 2. Backgrounds without pads

The older backgrounds have building pads painted in, which don't match the game. The game now draws the ground of each
district itself and needs only the landscape behind it.

- No pads, no buildings, no roads. Calm ground without strong patterns, because districts are drawn over it.
- The horizon must be straight and at the given height. Everything interesting belongs above it.
- WebP or PNG.

| File | Size | Horizon | Prompt |
|---|---|---|---|
| `bg_earth_wide.webp` | 2880 × 1800 | 23% from the top | Evening sky with first stars, layered blue mountains, green meadow in the foreground |
| `bg_earth_tall.webp` | 1440 × 3200 | 19% from the top | The same place |
| `bg_moon_wide.webp` | 2880 × 1800 | 23% from the top | Black sky, crater rims, grey plain; leave the sky at the upper right empty, the game puts Earth there |
| `bg_moon_tall.webp` | 1440 × 3200 | 19% from the top | The same place |

## 3. For step 2: the road to orbit

Done: the drill rig, the engine test stand, the test rocket with its parachute, the launch table, the Moon rocket and its
booster, the satellite, the lander, the flag, both cargo ships, Earth, the Moon and the three portraits. The originals
are in `art/objects/`. In the game they are cut out tightly, so the bottom edge of a picture stands on the ground.

The hatch of a cargo ship stays empty in the picture. The game puts what is inside on it.

### Evolved buildings

At level 5 a building splits into two versions, one that runs hot on little power and one that runs cool on a lot. The
two should be easy to tell apart by their outline.

| Building | Low power, hot | High power, cool |
|---|---|---|
| Ore Extractor | `bld_earth_ore_extractor_thermal.webp` Glowing red-hot drill | `bld_earth_ore_extractor_electric.webp` Slim drill with coils |
| Alloy Smelter | `bld_earth_alloy_smelter_blast.webp` Tall blast furnace | `bld_earth_alloy_smelter_induction.webp` Low furnace with a copper coil |
| Component Fab | `bld_earth_component_fab_press.webp` Heavy stamping press | `bld_earth_component_fab_laser.webp` Glass hall with laser arms |
| Hull Shipyard | `bld_earth_hull_shipyard_welding.webp` Welding frames and sparks | `bld_earth_hull_shipyard_magnetic.webp` Hull floating between magnets |
| Fuel Refinery | `bld_earth_fuel_refinery_cracking.webp` Tall column with a flame | `bld_earth_fuel_refinery_electrolyzer.webp` Clear tanks with bubbles |
| Solar Array | `bld_earth_solar_array_concentrator.webp` Mirrors around a bright tower | `bld_earth_solar_array_wide.webp` Many flat panels |
| Radiator Fin | `bld_earth_radiator_fin_bank.webp` A row of large fins | `bld_earth_radiator_fin_cryo.webp` Frosted tank with cold mist |
| Launch Pad | `bld_earth_launch_pad_rocket.webp` Pad with a service tower | `bld_earth_launch_pad_rail.webp` Long upward-curving rail |

The common silo has two versions as well: `bld_earth_common_silo_vault.webp` (the same silo with thicker, taller tanks) and
`bld_earth_common_silo_depot.webp` (the same silo with robot arms and open racks). The four conveyor openings must stay
where they are.

## 4. The Moon

The silo, Hull Shipyard, Fuel Refinery, Helium-3 Harvester, Battery Bank, Launch Pad and both sorters are in the game. The
originals are in `art/moon/`. They also stand on Earth once a building there was raised with Helium-3.

## 5. Mars

Every object of Mars has its real picture. The originals are in `art/mars/`.

## 6. The Belt

Every object of the Belt has its real picture. The originals are in `art/belt/`.

## 7. Europa

Every object of Europa has its real picture. The originals are in `art/europa/`. Jupiter, which stands in its sky and on
the map, is part of the background and drawn in code (`GiantDrawing.kt`).

## The Dyson Sphere

All pictures are there and wait for their update: `art/dyson/` holds the six parts and the finished sphere.

## 8. New worlds

Every world gets its own designs. No building may be a recolored copy of one on another world, so the pictures in
`art/shelved/` are not used for new worlds. Every world's Launch Pad is based on its own Hull Shipyard.

## Shelved

`art/shelved/` holds older pictures for Mars, the Belt and Europa, the older backgrounds, and a few buildings from before
version 3. They are not part of the app, and no world uses them any more.
