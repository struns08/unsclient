# Project instructions

- For each new release version, increment the final numeric segment in `gradle.properties` by one. Do not bump it for ordinary compile-only builds. For example, `0.22.43` becomes `0.22.44` on the next release.
- `fabric.mod.json` receives its version from the Gradle `version` property, and `/uns ver` reads that Fabric metadata at runtime. Keep the command dynamic; do not hardcode a second version string.
