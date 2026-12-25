# app/

The Android app, television, phone and tablet: activities, ExoPlayer, `TdDataSource`, services.

- Source sets: `main`; `catalog` or `chats` (what Home is, `-PdoghiHome`), `cast`/`nocast`,
  `play`/`noplay`, `vlc`/`novlc`; `smoke` and `testLive` for the workflow alone; `debug`, `dev`,
  `preview`, `promo`, `demo`. A class one side needs lives in that side's folder.
- `catalog` is what people get. `chats` has no Home of its own, so the shared chat screens behind the
  catalog can be tested through the shell (`.github/workflows/android-check.yml`).
- Android 6.0 is the floor: guard newer APIs (see `LegacyApiCompat.kt`).
- Every change needs its path under a remote and a look at idle CPU on a weak stick. Key rules per
  context are in [docs/agents/tv-keys.md](../docs/agents/tv-keys.md): read it before binding a key.
- Tests: `./gradlew :app:testDebugUnitTest` (Robolectric, JDK 21), about an hour on CI. A Compose test
  that asserts right after an async write must `waitUntil` the end state.
- `-Pshots=true` adds the picture generators (`*Shots` and `*RenderTest` classes) to the run; a normal
  run leaves them out (list in `app/build.gradle.kts`).
