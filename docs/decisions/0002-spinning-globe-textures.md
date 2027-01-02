# 0002 — Spinning globe textures on the Solar System map

## Decision
Add five compact seamless 2:1 equirectangular `.webp` surface textures (`planet_earth_map.webp`, `planet_moon_map.webp`, `planet_mars_map.webp`, `planet_europa_map.webp`, `planet_jupiter_map.webp`, 27–47 KB each) in `core-ui/src/main/res/drawable-nodpi/`.

## Why
Rotating flat 2D circular planet sprites turns the north and south poles sideways and makes continents spin like a wheel. Scrolling seamless 2:1 wrap-around maps horizontally inside a circular clip keeps each world's north–south axis pinned upright while continents, craters, storms, and ice fractures travel realistically across the globe under the stationary Sun day/night terminator. Rotation rates follow real-life sidereal periods scaled 1:1 with `GameClock.DAY_SEC` (1 Earth day = 1 game day = 3,600 s). The irregular Belt asteroid gently tumbles in 2D.

## Source & License
Original artwork generated specifically for Orbit Foundry in this repository (`generate_image`), owned by the project and distributed under the repository's `LICENSE` (zero cost, no third-party restrictions).
