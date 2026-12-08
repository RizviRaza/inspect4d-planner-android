# Inspect4D Planner (Android)

Plan Mavic 3E mapping missions on the DJI RC Pro Enterprise and hand them to DJI Pilot 2.

## Build the APK

**Option A: GitHub (no Android Studio needed)**
1. Create a new private repository on github.com and upload this whole folder (keep the `.github` folder).
2. Open the repository's **Actions** tab. The "Build APK" run starts on every push; wait for the green check (about 5 minutes).
3. Open the run and download **inspect4d-planner-apk** under Artifacts. Unzip it to get `app-debug.apk`.

**Option B: Android Studio**
1. File → Open → select this folder. Let Gradle sync finish.
2. Build → Build App Bundle(s) / APK(s) → Build APK(s).
3. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Install on the RC Pro Enterprise
1. Copy `app-debug.apk` to a microSD card and put it in the controller (or download it in the controller's browser).
2. Open the file manager on the controller, tap the APK, and allow installing from this source when asked.
3. Open **Inspect4D Planner** from the app list. Allow location when prompted so "My location" works.

## Field workflow
1. **Before leaving (with Wi-Fi or a phone hotspot):** open the site on the map, zoom in, and tap **Save this area** under Offline map.
2. **On site:** plan the grid or orbit, check it in **3D view**, tap **Save KMZ to controller**.
3. Files land in `Download/Inspect4D/`. In DJI Pilot 2: **Flight Route → Import Route (KMZ/KML)** and pick the file.
4. Review the route in Pilot 2 before flying. Your plan in Inspect4D is saved automatically, so you can switch apps freely.

## Setting the orbit center and height with the drone
Use this when the map imagery doesn't line up with the real structure.

**One-time setup: DJI app key.** Create an app at developer.dji.com (Mobile SDK, Android, package name `com.inspect4d.planner`) and copy its App Key. Either add it on GitHub as a repository secret named `DJI_API_KEY` (Settings → Secrets and variables → Actions), or paste it after `DJI_API_KEY=` in `gradle.properties`. The controller needs internet the first time you connect, so DJI can register the app.

**On site:**
1. Close DJI Pilot 2 (only one app can talk to the drone at a time), power on the drone, open Inspect4D, and choose Orbit.
2. Tap **Connect drone** and wait for "Connected".
3. Take off from the spot you'll fly the mission from. Hover straight over the center of the structure and tap **Record center**. Hold still for 3 seconds.
4. Fly to the height you want for the top ring and tap **Record height**. Hold still for 3 seconds.
5. Land, tap **Save KMZ to controller**, close Inspect4D, and fly the route in DJI Pilot 2 from the same takeoff spot.

**If the app ever closes unexpectedly**, the next launch shows a report. Tap **Save report** (it goes to `Download/Inspect4D`) and send it to your developer. If the DJI SDK itself crashes while loading, drone features turn off for that version so the planner keeps working.

## Flying the mission from this app
Instead of saving a KMZ for Pilot 2, you can fly the plan directly from Inspect4D (DJI Pilot 2 must be closed).
1. Plan the mission, then tap **Connect drone** in **Fly from this app** (bottom of the side panel).
2. Tap **Upload to drone**. Wait for "Mission uploaded".
3. Tap **Start**. The app checks GPS, battery and distance to the route, and asks you to confirm. From the ground, the drone takes off, climbs to the safe takeoff height, and flies the route.
4. While flying, a bar on the map shows progress and battery, with **Pause / Resume**, **Stop** (hover in place) and **Return home**. The pause button on the controller also pauses the mission.
5. If you change the plan after uploading, Start is blocked until you upload again.

## Project layout
- `app/src/main/assets/index.html`: the planner itself (same code as the desktop HTML, with libraries and fonts bundled for offline use)
- `app/src/main/java/.../MainActivity.kt`: hosts the planner, saves KMZ files, location permission
- `app/src/main/java/.../TileCache.kt`: stores map tiles on the controller for offline use
- `app/src/main/java/.../DroneLink.kt`: DJI Mobile SDK v5.21.0 connection, started by the Connect drone button
- `app/src/main/java/.../MissionLink.kt`: upload, start, pause, resume, stop and return home (DJI waypoint mission manager)
- `app/src/main/java/.../SdkGuard.kt`, `CrashLog.kt`: keep the app usable if the SDK crashes, and report why
- `app/src/main/java/.../PlannerApp.kt`, `UsbAttachActivity.kt`: SDK loading and the USB link, as in DJI's sample
- `keystore/inspect4d.jks`: fixed signing key so new builds install over old ones (keep the repository private)

## Updating the planner
Replace `app/src/main/assets/index.html` with a new version, keeping the local `lib/` and `fonts/` links, bump `versionCode` in `app/build.gradle.kts`, and rebuild.
