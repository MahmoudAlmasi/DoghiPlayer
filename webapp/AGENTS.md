# webapp/

The web player: SolidJS, pnpm, Vite. What LG and Samsung televisions open in their browser, and any
other browser too.

- Commands (from `webapp/`): `pnpm check` (types), `pnpm test:unit` (all node tests, seconds),
  `pnpm e2e` (Playwright, without `@slow`), `pnpm e2e:full`. The first run needs `pnpm rules` (JDK 21,
  builds the Kotlin rules from `core/` into `src/rules`).
- Layout: `src/` the page (`screens/`, `player/`, `stream/`, `sync/`, `tg/`, `ui/`, `store.ts` and what
  it re-exports), `tmdb/` the poster proxy worker, `shared/` code both the page and that worker import (never put it under `tmdb/`: every `/tmdb/` URL is a proxy call), `worker/` the small Worker that serves the built page, `tv/` the
  TV build, `e2e/` Playwright, `libav/` the decoder build.
- Reads from `core/`: `src/rules` (generated), `vite.config.ts` (i18n json), `skipTable.ts` and
  `formatline.ts` and `ownPoster.ts` (the own-picture file rules and the 2:3 cut, mirror `core` `CustomPoster.kt`; the picture stays in this browser and is never synced). Change both sides together.
- A new e2e test that counts real time is tagged `@slow`. Screenshots are written only with
  `WRITE_SHOTS=1`.
- `pnpm e2e:nightly` (`E2E_NIGHTLY=1`) adds the `@nightly` tests (the screen sweep, about 10 minutes) and
  runs every spec on WebKit; a normal run and the pull request run skip both. The `webkit` project's
  normal list is `WEBKIT_SPECS` in `playwright.config.ts`: add a spec there only when it tests Safari's
  own behaviour.
- Nothing here publishes by itself: see [docs/release.md](../docs/release.md).
