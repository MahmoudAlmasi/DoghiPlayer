# ui/

Shared Compose screens in `src/shared/kotlin`; `androidMain` holds what the app needs of the platform
and `jvmMain` the same for the machine the tests run on.

- Start from the design system (tokens, shared components) before a screen. Grep for an existing row
  or component first.
- A screen is done only with focus tests for the remote (`performKeyInput`, `assertIsFocused`) and a
  look at every form factor.
- Tests: `./gradlew :ui:jvmTest` (JDK 21). `SyntheticAccount` (`src/synthetic`) is the large-account
  fixture for scale tests.
- No `!!`, `.first()` or `[0]` on data from outside.
