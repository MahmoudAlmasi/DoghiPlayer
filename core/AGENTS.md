# core/

Kotlin Multiplatform, shared by the app and the web player.

- `src/pureMain/kotlin` is the real common code: pure Kotlin, no JDK, no TDLib. It also builds for
  the browser (js). The web player in `webapp/` runs the rules from it: `pnpm -C webapp rules`
  (`./gradlew :core:webRules`) writes Kotlin/JS into `webapp/src/rules`. A change to a rule here
  needs the web checked too.
- `src/commonMain/kotlin` is only the android and jvm half (TDLib, the JDK). Its name is misleading.
- `i18n/*.json` under resources is read by the web build too (`webapp/vite.config.ts`).
- Tests: `./gradlew :core:jvmTest` (JDK 21). A new parser of outside data gets its line in
  `GarbageInputTest`.
- New user text goes into `en.json` (keys sorted).
- Mirrored in the web player: `webapp/src/skipTable.ts` (generated from Kotlin by
  `scripts/gen-skip-table.py`) and `formatline.ts`. Change both sides together.
