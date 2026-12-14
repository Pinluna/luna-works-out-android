# Luna Works Out — Android

A native Android companion to the desktop **Luna Works Out** app. It records a
workout with the phone's GPS — live distance, elapsed time, speed and pace,
altitude and elevation gain, and the route on a real map — entirely on the
device. Saved workouts open on a satellite journey view with an animated
route replay, an altitude profile, and a speed gauge. There are no accounts,
no cloud, and no analytics.

- **Package:** `dev.luna.worksout`
- **Min Android:** 8.0 (API 26)
- **Target/compile:** API 37 (compile against 37.2), built with AGP 9.5.3 and
  Kotlin 2.2.10 (AGP built-in Kotlin)
- **Stack:** Kotlin, Jetpack Compose (Material 3), osmdroid + OpenStreetMap
  tiles, Play services fused location with a `LocationManager` fallback, a
  location foreground service

## What V1 does

- A one-time local profile on first launch: name, date of birth, and Woman/Man
  gender. No account and no server; edit it later from the home screen. The
  walking and running icons follow the chosen gender; hiking uses its own pair.
- Start a run, ride, walk, hike, or drive and record it in a foreground service,
  so the screen can turn off and the workout keeps going. Recording only starts
  once GPS is confirmed at ±10 m or better.
- Live distance, elapsed time, current speed (km/h), current pace (min/km),
  current altitude, elevation gain, and GPS accuracy, plus a colour speedometer
  that tops out at 20 km/h (run/walk/hike), 40 km/h (ride) or 300 km/h (drive).
- Real map with the recorded polyline, auto-following while recording.
- Pause and resume (in the app or from the notification), finish, or discard.
- Finishing opens a review with the whole route and its numbers: give the
  workout a name, then save or discard. The route is locked once saved; an
  unfinished review survives the app being killed.
- Saves one JSON file per workout in app-private storage.
- History on the home screen and a detail screen with:
  - satellite route playback on a still, north-up map fitted to the whole
    route: only the activity-icon marker travels, with play/pause, replay and
    a scrub slider;
  - distance, time, average time per kilometre, ascent, and peak speed;
  - an average-speed speedometer with the peak marked;
  - an altitude-versus-distance profile with low/high points and descent;
  - **Export GPX** through the system share sheet;
  - **Export video**: a portrait 1080×1920 MP4 of the journey with the map,
    route, activity icon and the summary numbers burned in, saved to
    `Movies/Luna Works Out/` and offered to the share sheet.
- Week-to-date summary on the home screen.

Out of scope for V1: splits, auto-pause, countdown, vibration cues, cloud sync,
importing GPX back into the phone, and true 3D map tilt or buildings. The
journey playback draws the line in 2D over satellite imagery. Those may come
later.

## Build

The project uses the Gradle wrapper, so no Gradle install is needed.

```bash
# JDK 17+ is required; this project pins JDK 21 in gradle.properties
cd luna-works-out-android

# One-time: make sure the SDK has API 37.2 and build-tools 37
sdkmanager "platforms;android-37.2"
# local.properties is not committed; create it with your SDK path:
echo "sdk.dir=$HOME/android-sdk" > local.properties

./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

The debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk` (about 15 MB).

`compileSdk` uses AGP 9's minor-version DSL (`release(37) { minorApiLevel = 2 }`)
because Compose 1.13 requires API 37.1 or newer to compile. If your SDK only has
`platforms;android-37.0`, install 37.2 or newer.

## Install on a phone

1. On the phone, enable **Developer options → USB debugging**.
2. Connect by USB, accept the debugging prompt, then:

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

3. Open **Luna Works Out**, allow location (and notifications on Android 13+),
   pick an activity type, and tap **Start recording**.

For an accurate first test, start outdoors with a clear view of the sky and wait
for the accuracy notice to disappear before moving. The screen can be locked;
recording continues in the foreground service and the notification shows live
distance and time. Use the notification action or the app to pause/resume.

Debug builds are signed with the standard debug key. For a shareable release
build, add your own signing config and run `./gradlew :app:assembleRelease`.

## Privacy and storage

- Workouts live in the app's private files directory:
  `files/activities/<id>.json`. They are not readable by other apps.
- The profile is `files/profile.json` in the same private storage, owner-only,
  and uses the desktop app's field names.
- `android:allowBackup="false"`, and Android 12+ backup/transfer rules exclude
  everything.
- The only network use is downloading map tiles from OpenStreetMap or Esri while
  a map is visible, plus Play services location assistance if the device
  supports it. Tiles are cached in the app's cache directory, so a repeated
  route still draws without a connection.
- GPX export goes through the system share sheet; you choose the destination.
- No permissions beyond location, notifications, foreground service, network,
  and a wake lock used only while recording.

## Data format

The JSON shape matches the desktop app's activity files:

```json
{
  "version": 1,
  "id": "20261209-081500-ab12",
  "name": "Morning run",
  "type": "run",
  "notes": "",
  "source": "phone",
  "started_ms": 1766000000000,
  "elapsed_s": 1845,
  "distance_m": 5120.4,
  "elevation_gain_m": 42.0,
  "max_speed_mps": 4.2,
  "points": [[52.3791, 4.9003, 12.5, 1766000000000]]
}
```

`max_speed_mps` is an addition; the desktop app ignores keys it does not know,
and older phone recordings without it fall back to a peak derived from the
track. The same applies to the `drive` activity type: the phone records it, and
the desktop GPX import reads an unknown type as a run.

Because the app is sandboxed, the practical bridge to the desktop app is
**Export GPX** on the detail screen and **Import GPX** in the desktop app.

## Recording behaviour

- The Start button stays locked until a fresh fix is ±10 m or better. The home
  screen listens with the Play services fused provider (network-assisted, usually
  fast) and the raw provider at the same time, and unlocks on whichever produces
  a good fix first. A fix may be up to 15 seconds old and still count.
- That confirmed fix seeds the workout as its first point, so recording begins
  with real data instead of another cold search.
- GPS fixes with accuracy worse than 50 m are ignored for distance and the
  route; the UI warns above 25 m.
- A point is added when the phone moved at least 1 m or 5 seconds passed.
- Speed is smoothed (55% previous / 45% new) and comes from the GPS report when
  available, otherwise from distance over time. The highest smoothed speed is
  saved as `max_speed_mps` and marked on the detail speedometer.
- Elevation gain ignores rises under 1.5 m and breaks the chain on fixes
  without altitude. Current altitude is shown live from fixes that carry one.
- The detail screen's journey playback draws the route in over Esri satellite
  tiles; it is 2D (no camera tilt) but includes play/pause, replay and scrubbing.
- Finish writes the workout as a draft. The review screen only renames it; the
  tracker's pause-aware elapsed time, distance and speed peak are saved as
  recorded.
- Elapsed time uses `SystemClock.elapsedRealtime()`, so it keeps counting while
  the device sleeps; pausing freezes it.
- A partial wake lock is held while the service runs so GPS updates keep
  arriving with the screen off.
- If the app process is killed mid-workout, the foreground service restarts but
  the in-memory session is lost. This is a known V1 limitation; finishing or
  pausing normally before the system reclaims the app avoids it.

## Project layout

```
app/src/main/java/dev/luna/worksout/
  MainActivity.kt          single-activity screens, permission flow
  LunaApp.kt               osmdroid configuration
  model/                   Workout, TrackPoint, RouteMath
  data/WorkoutStore.kt     atomic JSON files, plus one draft per review
  export/VideoExporter.kt  MP4/H.264 journey video through MediaCodec
  data/Profile.kt          local profile model, desktop-compatible JSON
  data/ProfileStore.kt     atomic profile.json
  tracking/Tracker.kt      recording state machine, GPS filtering, live stats
  tracking/GpsGate.kt      warm fused + raw listener that confirms a fix
  tracking/FixRules.kt     the ±10 m / 15 s confirmation rule
  tracking/TrackingService.kt  foreground service, notification, wake lock
  export/GpxWriter.kt      GPX 1.1 writer
  export/GpxShare.kt       cache + FileProvider + share sheet
  ui/                      Compose screens, glass styling, map view
  ui/RouteMap.kt           OSM / Esri map, partial route and moving marker
  ui/RouteReviewScreen.kt  one-time naming review before saving
  ui/JourneyMap.kt         satellite journey playback with controls
  ui/ElevationChart.kt     altitude-versus-distance profile
  ui/Speedometer.kt        half-circle gauge with a glowing active speed
  ui/ActivityIcons.kt      traced walk/run/hike/ride/drive vector icons
app/src/test/               JVM unit tests (math, JSON, profile, GPX, rules)
```

## Tests

58 JVM unit tests cover the distance, altitude, interpolation and peak-speed
maths, JSON round-trip and desktop schema compatibility, the profile format and
atomic store, route trimming and draft handling, the ±10 m GPS confirmation
rule, GPX validity/escaping, and unit formatting. They run without an emulator:

```bash
./gradlew :app:testDebugUnitTest
```

`./gradlew :app:lintDebug` is clean of errors.
