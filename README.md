# ZEN HOOPS

A from-scratch 3D basketball game for Android. No Unity. No Godot. No PC.
Plain Java + OpenGL ES 2.0, compiled into a real APK by GitHub Actions every
time code is pushed to this repo.

Part of the ZEN project - the same ZEN behind the 2K20 green-meter mod.
The shot meter here uses the exact same ZEN green window as that mod: 59.4% to 68.8%.

## Install on your phone (2 minutes, no PC)
1. Open this repo in your phone browser.
2. Tap **Releases** and open the latest build.
3. Download **app-debug.apk** and install it (Android may ask to allow installs from your browser - allow it).

Alternative: Actions tab -> latest run -> download the APK artifact (needs GitHub login).

## Controls (v0.1)
- **HOLD** anywhere: the shot meter starts filling at one constant ZEN speed. No ramp-up, no delay.
- **RELEASE** with the tip inside the GREEN window: green light. The shot goes dead-center. +3.
- Release outside the window: punished. Slightly early = front rim. Late = long, backboard brick. Way off = airball.
- Rim and backboard are real physics: lucky rattles can still drop, but the ZEN rule stands - only green is reliable.

## What is in v0.1
- Landscape 3D court, hoop, backboard, rim with net ring, wood floor with markings
- A shooter and a basketball with flight physics (gravity, rim bounce, board bounce, floor bounce)
- Geometric swish detection (the ball has to actually go through the ring)
- Constant-speed shot meter with the ZEN green window and live HUD

## Tech
- 100% Java, single GLES 2.0 shader program, zero third-party libraries
- minSdk 21 (Android 5.0+), targetSdk 34
- Built with JDK 17, Gradle 8.6, Android Gradle Plugin 8.2.2 on GitHub's ubuntu runner
- `.github/workflows/build.yml` builds debug + release APKs, uploads them as artifacts and attaches them to a Release automatically. Build logs are posted to issue #1.

## Roadmap
- v0.2: move the shooter, dribble, simple defender, 2-point shots inside the arc
- v0.3: real player models + signature animations, face textures from player PNG reimports
- v0.4: roster system (.ros loading), difficulty depth like the 2K20 ZEN mod
- v0.5: packed assets (OBB style), custom courts and jerseys
