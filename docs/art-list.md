# Art list for Milestone 1

The game runs without any of these. Until a picture arrives it uses a stand-in. Swapping one in takes a small code change
each, so it is enough to send the files.

## Style for every picture

Add this to each prompt:

> Isometric 3D game asset, clean rounded shapes, soft studio light from the upper left, friendly industrial design,
> cream-white panels, slate-blue metal, small glowing orange details, no text, no logos, no people.

For the Moon, replace the colors with "white panels, light grey metal, small glowing cyan details".

- **Buildings:** PNG with a transparent background, 768 × 768. One building on an eight-sided base, seen from the same
  angle as the present ones. The base touches the bottom edge of the picture, with a small margin at the sides.
- **Check for leftovers:** gaps inside a building must be see-through too. The present Ore Extractor has white patches
  between its legs.
- Send the files in any way you like. File names go in `core-ui/src/main/res/drawable-nodpi/`.

## 1. Most wanted

These two borrow a picture that belongs to another building.

| File | Prompt |
|---|---|
| `bld_earth_hull_shipyard.png` |Isometric 3D game asset, clean rounded shapes, soft studio light from the upper left, friendly industrial design, cream-white panels, slate-blue metal, small glowing orange details, no text, no logos, no people. A shipyard: an open gantry with a half-built rocket hull lying in it, a crane arm, welding sparks |
| `bld_earth_fuel_refinery.png` |Isometric 3D game asset, clean rounded shapes, soft studio light from the upper left, friendly industrial design, cream-white panels, slate-blue metal, small glowing orange details, no text, no logos, no people. A fuel refinery: two round tanks, a slim distillation column, curved pipes, a small orange flame |
| `bld_earth_ore_extractor.png` |Isometric 3D game asset, clean rounded shapes, soft studio light from the upper left, friendly industrial design, cream-white panels, slate-blue metal, small glowing orange details, no text, no logos, no people. A mining drill rig over a dark shaft, sturdy legs, an ore hopper at the side (replaces the one with white patches) |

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

| File | Size | Prompt |
|---|---|---|
| `prj_engine_test_stand.png` | 768 × 768 | A rocket engine bolted upright in a concrete test stand, flame trench below |
| `prj_test_rocket.png` | 512 × 1024 | A small stubby test rocket on a simple launch table |
| `prj_satellite.png` | 512 × 512 | A small satellite with two solar wings, no base |
| `prj_moon_lander.png` | 768 × 768 | A four-legged Moon lander with gold foil, no base |
| `crew_engineer.png` | 512 × 512 | Portrait, head and shoulders: a cheerful chief engineer with grease on one cheek (leave out "no people") |
| `crew_scientist.png` | 512 × 512 | Portrait: a curious scientist with round glasses |
| `crew_pilot.png` | 512 × 512 | Portrait: a relaxed pilot in a flight jacket |

### Evolved buildings

At level 5 a building splits into two versions, one that runs hot on little power and one that runs cool on a lot. The
two should be easy to tell apart by their outline.

| Building | Low power, hot | High power, cool |
|---|---|---|
| Ore Extractor | `bld_earth_ore_extractor_thermal.png` Glowing red-hot drill | `bld_earth_ore_extractor_electric.png` Slim drill with coils |
| Alloy Smelter | `bld_earth_alloy_smelter_blast.png` Tall blast furnace | `bld_earth_alloy_smelter_induction.png` Low furnace with a copper coil |
| Component Fab | `bld_earth_component_fab_press.png` Heavy stamping press | `bld_earth_component_fab_laser.png` Glass hall with laser arms |
| Hull Shipyard | `bld_earth_hull_shipyard_welding.png` Welding frames and sparks | `bld_earth_hull_shipyard_magnetic.png` Hull floating between magnets |
| Fuel Refinery | `bld_earth_fuel_refinery_cracking.png` Tall column with a flame | `bld_earth_fuel_refinery_electrolyzer.png` Clear tanks with bubbles |
| Solar Array | `bld_earth_solar_array_concentrator.png` Mirrors around a bright tower | `bld_earth_solar_array_wide.png` Many flat panels |
| Radiator Fin | `bld_earth_radiator_fin_bank.png` A row of large fins | `bld_earth_radiator_fin_cryo.png` Frosted tank with cold mist |
| Launch Pad | `bld_earth_launch_pad_rocket.png` Pad with a service tower | `bld_earth_launch_pad_rail.png` Long upward-curving rail |
| Cargo Silo | `bld_earth_cargo_silo_vault.png` Wide low vault | `bld_earth_cargo_silo_depot.png` Open racks with a robot arm |

## 4. For step 3: the Moon

| File | Prompt |
|---|---|
| `bld_moon_hull_shipyard.png` | As on Earth, in Moon colors |
| `bld_moon_fuel_refinery.png` | As on Earth, in Moon colors |
| `bld_moon_helium3_harvester.png` | A wide harvester scooping grey dust, with a glowing cyan tank |
| `bld_moon_battery_bank.png` | A block of large battery cells with cyan charge lights |

## Shelved

`art/shelved/` holds the pictures for Mars, the Belt and Europa and the older backgrounds. They are not part of the app.
The buildings return with their worlds.
