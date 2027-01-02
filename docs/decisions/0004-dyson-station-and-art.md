# 0004: Solar Construction Station, Layered Dark-Metal Dyson Art, and Unique Perks

## Decision
1. **Solar Construction Station**: Move Dyson Sphere construction out of planet Research menus into a dedicated orbital destination (`DysonStationState`) unlocked by a starter Earth milestone (`DYSON_STATION_DEPLOY`) after Europa's Superconduction. Every Dyson part requires materials from all five worlds delivered via cargo rockets to the Station's vault, builds one part at a time over real time (30m to 3h, offline-capable), and only activates its empire-wide perk after its assembly cinematic completes (including when a part finishes while the player is away).
2. **Six Unique Empire-Wide Perks**: Replace the flat +10% power per part with six distinct empire-wide upgrades:
   - Foundation Ring: +25% Mining & Extraction
   - Power Collector: +35% Power Generation
   - Mirror Sail: +25% Smelting & Crafting
   - Cooling Ring: -25% Building Power Demand
   - Control Station: +40% Cargo Ship Speed & Capacity
   - Sphere Core: Dyson Overdrive (+100% Power & +25% All Output)
3. **3-Act Ignition Finale**: Replace the abrupt completion with an interactive **Ignite Dyson Sphere** trigger followed by a 3-act sequence (Triumph -> Overload Surge -> Alien Rift cliffhanger foreshadowing Heavy, Dim, and Fever worlds) and a Replay Finale button at the Station.
4. **Cohesive Dark-Metal Layered Art**: Replace the seven mismatched Dyson sprites and add a Solar Construction Station sprite (`dys_foundation_ring.webp`, `dys_power_collector.webp`, `dys_mirror_sail.webp`, `dys_cooling_ring.webp`, `dys_control_station.webp`, `dys_core.webp`, `dys_sphere.webp`, `dys_construction_station.webp`) in `core-ui/src/main/res/drawable-nodpi/`. All eight sprites are original AI-generated artwork created specifically for Orbit Foundry (no third-party copyrighted material), converted to 512x512 transparent WebP (20 KB – 66 KB each), aligned to a single Sun-centered dark obsidian-titanium + gold & cyan megastructure geometry.

## Consequences
- `BodyId` remains the five playable planets, preserving full save compatibility (`dysonStation` and `toDysonStation` default cleanly on older saves).
- Existing flat +10% power assertions in `DysonSphereTest.kt` are updated to verify the six new perks and Station workflow (requiring `test-change-approved` on the PR).
