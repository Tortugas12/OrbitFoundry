# Changelog

## Unreleased
- Changed the unloading progress bar on arriving cargo ships and in the Landing Pad panel to start full and drain down to empty (`Cargo left: X / Y`) as resources unload.
- Applied planet day/night lighting to the built-in Landing Pad and cargo ships so they darken naturally during night on the Moon like the rest of the factory (while engine flames and progress badges stay bright).
- Fixed a freeze when traveling between worlds (such as Belt to Earth) where a repeat voyage could stall on a black screen with a non-responsive Skip button.
- Widened Europa's orbit around Jupiter so Europa never clips Jupiter, and drew all Solar System planet and moon labels on top so Earth and Jupiter never cover Moon or Europa labels.
- Fixed four layout issues across small phones and large text: compacted side-by-side district temperature signs on narrow screens so they never overlap, stacked the Power card's made/needed lines so "MW needed" never clips, wrapped the 5-option Silo loss warning buttons cleanly so "Always" and "Never" never split mid-word, and spaced Settings switch labels so "Show messages from the crew" never touches its switch.
- Every screen is now pictured on five window sizes by the tests, for review before a pull request.
- Moved the built-in Landing Pad directly above the Common Silo on all screen sizes and replaced its connector line with the game's real moving conveyor belt artwork feeding straight into the Silo.
- Moved cargo ship loading/unloading progress bars and badges above the rocket so the Launch Pad level indicator never covers them.
- Hid cargo ships from Solar System orbit while they are landed and unloading on a destination planet, and fixed the flashing dotted flight path for ships waiting in orbit.
- Removed flags from planets on the Solar System screen and added realistic pinned-axis spinning globe textures (Earth, Moon, Mars, Europa, Jupiter, plus a gently tumbling Belt asteroid) turning at real-life rotation rates scaled 1:1 to 1 game day.
- Emulator tests are skipped on pull requests that do not touch the app.
- Pull requests now build a signed release app as well as a debug app to test with.
- Added a built-in Landing Pad with its own unloading conveyor right beside each planet's Common Silo so visiting ships never sit on top of a planet's Launch Pads.
- Made incoming cargo ships unload over time via the Landing Pad conveyor (~60s at normal power), with an `X / Y` progress bar on the ship, in the tappable Landing Pad panel, and in Missions.
- Added mixed-cargo full-silo handling: ships unload what fits, then wait on the Landing Pad with an amber **Silo full** warning (naming the full resource) and a quick button to adjust Silo space; extra arriving ships wait in orbit (**Waiting to land**).
- Added full liftoff and landing animations on both source Launch Pads and destination Landing Pads, keeping the origin planet's ship sprite across the entire round trip.
- Shrunk Solar System cargo ships to satellite scale, removed the dotted destination circle while keeping the dotted flight line, and smoothed Solar System flight animation to 60fps.
- Restricted **Request resources** to idle Launch Pads only (busy pads show as **On mission**), and renamed cargo presets to `1 trip` / `2 trips` / `5 trips`.
- Tightened the Top Bar **Power** card to fit its content and added vertical spacing so resource chip backgrounds never bleed into the top row.
- Added shared agent rules, GitHub checks for them, and releases from `release-` branches.
- The app version now comes from `VERSION`.
- Decluttered the top bar so it shows the current planet name, Solar System, and Research, with resources always on their own row so they never overlap on windowed desktop.
- Added Solar System Planet Popups with full production stats, a **View planet** button for the current planet, **Travel here** for other unlocked planets, and **Request resources** to start multi-trip supply missions from any world with a Launch Pad.
- Added a **Missions** overview in the Solar System showing percent complete, overall time remaining, each ship's live status and time remaining, and a **Cancel mission** button.
- Made Launch Pads load cargo and fuel via conveyors per second, fly distance-based round trips accelerated by major Launch Pad milestone levels (5, 10, 20), and stay empty with no conveyor intake while the ship is away.
- Replaced Launch Pad art with empty pads (ships sit on top while docked) and Y-sorted buildings with belt sorters so upper buildings draw behind sorters below them.
