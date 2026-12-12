# Pulse Vector

An original neon rhythm-platformer for Android phones. You tap and hold through beat-synced
levels in eight movement modes. Everything is original: the levels, the procedurally drawn art,
the synthesized music and sound effects, and the engine.

## Features

- **Eight modes:** Cube, Ship, Ball, UFO, Wave, Robot, Spider and Swing.
  - Mini and normal sizes.
  - Gravity flips and reverse/forward direction.
  - Mirror portals and teleport portals.
  - Five speeds.
- **Dual mode** (two icons, one touch), a **2-player** level (split screen), and a **platformer** level with free movement, checkpoints and an end gate.
- **Objects:**
  - Ten orb types and five pad types.
  - Spikes, thorns, saws and spike walls.
  - Blocks, slabs, platforms and 45°/22° slopes.
- **11 official levels** from Easy to Extreme, three secret coins each.
  - A solver bot proves every level completable, coins included (see *Verification*).
- **Practice mode:**
  - Automatic and manual checkpoints.
  - Optional practice music.
  - Progress tracking for normal and practice runs.
- **Level editor:**
  - Place, move, rotate, flip, scale, layer, duplicate and delete objects.
  - Swipe-paint, box select, undo and redo.
  - Grid snapping, pinch zoom and instant playtest from any start position.
  - Colour channels and backgrounds.
  - Triggers: Move, Pulse, Alpha, Toggle, Spawn, Rotate, Color and Shake.
  - Song selection, song offset and beat grid lines.
  - Save, load, rename, duplicate, delete, and share or import levels as text.
- **Customization:**
  - Unlockable icons for every mode (72 in total).
  - Primary and secondary colours, and a glow toggle.
- **Progression:**
  - 32 achievements with unlock rewards.
  - Detailed statistics.
  - All progress saved locally with a backup copy.
- **Audio and visuals:**
  - 12 original songs composed by an algorithm and synthesized in real time.
  - Music-synced pulses, particles, trails, shake and transitions.
  - Animated backgrounds.

## Installing

A prebuilt, signed APK is at `release/PulseVector.apk`. It needs Android 5.0 (API 21) or newer.

1. Copy it to your phone.
2. Allow "install unknown apps" for your file manager.
3. Open the APK to install it, or run `adb install -r release/PulseVector.apk`.

## Building the APK

### Android Studio / Gradle
Open the project folder in Android Studio (Giraffe or newer), or run:

```
./gradlew :app:assembleRelease
```

The release build is signed with the debug key so it installs directly:
`app/build/outputs/apk/release/app-release.apk`.

### Command line, without Gradle
`tools/build_apk.sh` builds and signs an APK using only the SDK command-line tools:

- `aapt2`
- `javac`
- `d8`, `dx` or `dalvik-exchange`
- `zipalign`
- `apksigner`

```
ANDROID_HOME=/path/to/sdk tools/build_apk.sh build/PulseVector.apk
adb install -r build/PulseVector.apk
```

## Architecture

```
app/src/main/java/com/pulsevector/
  core/            pure Java engine (no Android imports)
    game/          level model, object registry, 240 Hz deterministic physics (World, Player)
    gfx/           CPU quad batcher, atlas, font, colour helpers, RenderBackend interface
    render/        camera, backgrounds, particles, world and player renderers
    audio/         algorithmic composer + stateless synth (SongPlayer), mixer, SFX
    ui/            immediate-mode UI (buttons, sliders, scrolling, panels)
    screens/       menu, level select, game, garage, achievements, stats, settings, editor
    save/          key/value save file and progression/achievements
  android/         MainActivity (GLSurfaceView), GLES2 backend, AudioTrack thread, platform services
desktop/src/       build-time tools: atlas generator, level generator + solver, test harness
tools/             APK build script
```

- **Simulation:**
  - A fixed 240 Hz step, with interpolation when rendering.
  - Touch events carry their hardware timestamps and are applied at the exact sub-step they happened, so input lag does not depend on frame rate.
- **Rendering:**
  - Each frame is a few large draw calls (one per atlas page and blend change).
  - Vertices are packed on the CPU and use premultiplied alpha.
- **Audio:**
  - Music is a pure function of time, so restarts and practice checkpoints seek instantly and stay in sync.
  - The mixer compensates for the output buffer latency, and there is a user offset slider.

## Verification tools (desktop, run from the repo root)

```
javac -d out $(find app/src/main/java/com/pulsevector/core desktop/src -name '*.java')
java -cp out com.pulsevector.desktop.AtlasGen      # regenerate art atlases, font, launcher icons
java -cp out com.pulsevector.desktop.LevelGen      # rebuild + prove all official levels
java -cp out com.pulsevector.desktop.Shots /tmp/shots   # render every screen with the software renderer
java -cp out com.pulsevector.desktop.Tests         # physics / save / editor / input tests
```

## Credits

- The font is Inter (SIL Open Font License), rasterized into the font atlas.
- All other art, music, sound and levels are generated by the code in this repository.
