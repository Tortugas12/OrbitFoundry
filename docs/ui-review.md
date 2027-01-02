# Screen review

Any change to what the player sees is reviewed from pictures before its pull request.

## Take the pictures
```
./gradlew :app:testDebugUnitTest --tests 'com.orbitfoundry.app.screens.*'
```
No emulator is needed. Each folder in `app/build/outputs/roborazzi/` is one window size and holds a picture of every
screen and `layout-problems.txt`. CI uploads the same folder as the `ui-screenshots` download.

A new screen, panel or popup is added to `screens` in `app/src/testDebug/java/com/orbitfoundry/app/screens/Screens.kt`.

## Review them
Read `layout-problems.txt`, then **open every picture** of each screen you touched, and of the screens that share its
parts, on every size. Judge what is really in the picture, and zoom in by opening single pictures.

| Check | Look for |
|---|---|
| Padding | Equal space on matching sides; nothing touching an edge or another element |
| Alignment | Shared left edges and baselines; icons centered on their text |
| Layering | No label, badge or popup covering another; the right thing on top |
| Sizing | Matching elements the same size; easy to tap; pictures not stretched or tiny |
| Text | All words present; none cut off, split mid-word or wrapped awkwardly, above all with large text |
| Contrast | Text readable on its background |
| Consistency | The same spacing, type, colors and corners as the other screens |
| Space | No large empty areas or crowding at one size |

## Report
In the pull request, give one line per screen and size you touched: pass, or what is wrong. Say what you fixed.
Report problems that were already there too, but only fix them when asked. Never report a picture you did not open.

Pictures do not show motion, system bars or how a real device draws, so the emulator audit is still needed.
