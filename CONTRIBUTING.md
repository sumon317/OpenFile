# Contributing to OpenFile

Thanks for your interest in improving OpenFile! Contributions of all kinds are welcome: bug reports, feature ideas, documentation, translations and code.

## Getting started

1. **Fork** the repository and clone your fork.
2. Install the prerequisites:
   - **JDK 17 or 21**
   - **Android SDK 36** (via Android Studio or the command-line tools)
3. Build and test locally:

```bash
# Debug APK
./gradlew assembleDebug

# Fast JVM & Robolectric unit tests
./gradlew testDebugUnitTest

# Signed release build (requires KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD)
./gradlew assembleRelease
```

## Making a pull request

1. Create a branch from `main`:
   `git checkout -b feat/short-description`
2. Keep changes focused - one feature or fix per PR.
3. Follow the existing code style (Kotlin + Jetpack Compose, Material 3) and match the conventions of the surrounding files.
4. Add or update tests when you change behavior (`app/src/test/...`).
5. Run `./gradlew testDebugUnitTest` before pushing.
6. Open the PR against `main` and fill in the template. CI (Android CI & Release) must pass.

## Reporting bugs and requesting features

Use the [issue templates](https://github.com/sumon317/OpenFile/issues/new/choose). Include the app version, Android version, device and steps to reproduce.

## Security issues

**Do not open a public issue for security vulnerabilities.** Follow [SECURITY.md](SECURITY.md) instead.

## Code of conduct

Participation in this project is governed by the [Code of Conduct](CODE_OF_CONDUCT.md).

## License

By contributing, you agree that your contributions are licensed under the project's [GPL-3.0 license](LICENSE).
