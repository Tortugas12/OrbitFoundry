# Changelog

## Unreleased
- Pull requests now build a signed release app as well as a debug app to test with.
- Added shared agent rules, GitHub checks for them, and releases from `release-` branches.
- The app version now comes from `VERSION`.
- Decluttered the top bar so it shows the current planet name, Solar System, and Research, with resources always on their own row so they never overlap on windowed desktop.
- Added Solar System Planet Popups with full production stats, a **View planet** button for the current planet, **Travel here** for other unlocked planets, and **Request resources** to start multi-trip supply missions from any world with a Launch Pad.
- Added a **Missions** overview in the Solar System showing percent complete, overall time remaining, each ship's live status and time remaining, and a **Cancel mission** button.
- Made Launch Pads load cargo and fuel via conveyors per second, fly distance-based round trips accelerated by major Launch Pad milestone levels (5, 10, 20), and stay empty with no conveyor intake while the ship is away.
- Replaced Launch Pad art with empty pads (ships sit on top while docked) and Y-sorted buildings with belt sorters so upper buildings draw behind sorters below them.
