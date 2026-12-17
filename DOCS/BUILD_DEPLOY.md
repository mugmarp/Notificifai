# Build & Deployment Guide
## Noticifai (`com.noticifia.app`)

---

## 1. Prerequisites

| Tool | Version / Setting |
|---|---|
| JDK | 17 (Temurin recommended) |
| Gradle | 9.6.0 (via committed `./gradlew`) |
| Android Gradle Plugin | 9.4.0 |
| Kotlin Compose Plugin | 2.4.20 |
| Android SDK | `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools` |

> Never commit `local.properties` or production signing keystores. Android Studio generates `local.properties` automatically; `debug.keystore` is excluded in `.gitignore` and generated automatically in CI when needed.

---

## 2. Local Commands

```bash
chmod +x gradlew

# Debug APK (signed with debug.keystore)
./gradlew assembleDebug --no-daemon
# -> app/build/outputs/apk/debug/app-debug.apk

# Release APK (R8 shrinking enabled; unsigned locally unless signing properties provided)
./gradlew assembleRelease --no-daemon
# -> app/build/outputs/apk/release/app-release-unsigned.apk
# -> app/build/outputs/mapping/release/mapping.txt

# Release AAB (for Google Play)
./gradlew bundleRelease --no-daemon
# -> app/build/outputs/bundle/release/app-release.aab

# Unit & Robolectric tests
./gradlew testDebugUnitTest --no-daemon

# Android Lint
./gradlew lintDebug --no-daemon
```

---

## 3. GitHub Actions CI/CD

### 3.1 Continuous Integration (`.github/workflows/build.yml`)
Runs on `push` (`main`, `develop`) and `pull_request` (`main`). Produces **Debug builds and checks only** (no Release APKs are built on routine pushes or PRs):

1. `build` — Generates ephemeral `debug.keystore` if absent, runs `./gradlew assembleDebug --no-daemon`, uploads artifact **`app-debug-apk`**.
2. `test` — Runs `./gradlew testDebugUnitTest --no-daemon`, uploads artifact **`test-report`**.
3. `lint` — Runs `./gradlew lintDebug --no-daemon`, uploads artifact **`lint-report`**.

All three jobs install `platforms;android-37.0` and `build-tools;37.0.0` explicitly via `sdkmanager` after `android-actions/setup-android@v4` accepts licenses and installs `platform-tools`.

### 3.2 Release & Confirmed Tagging (`.github/workflows/release.yml`)
Builds **Release APK** and **Release AAB** as separate jobs with separate downloadable outputs:

- **`release-apk` job**: Runs `./gradlew assembleRelease`, signs the APK if keystore secrets are present, and uploads separate artifacts **`app-release-apk`** (`noticifai-release-signed.apk` or `-unsigned.apk`) and **`release-mapping`** (`mapping.txt`).
- **`release-aab` job**: Runs `./gradlew bundleRelease`, signs the AAB if keystore secrets are present, and uploads separate artifact **`app-release-aab`**.
- **`publish` job** (only on confirmed releases): Runs on `v*` tag pushes or when manually triggered with `confirm_release = true` + `release_tag = vX.Y.Z`. Validates signing secrets, tags the exact commit (for `workflow_dispatch`), and publishes a GitHub Release with individual assets (`noticifai-release-signed.apk`, `noticifai-release-signed.aab`, `mapping.txt`).

#### Two Ways to Use the Release Workflow
1. **Test a Release APK/AAB without tagging a public release**:
   - In GitHub **Actions → Release → Run workflow**, pick your branch/commit and keep **`confirm_release = false`**.
   - Download `app-release-apk` / `app-release-aab` from the workflow artifacts to verify on a device. No git tag or GitHub Release is created.
2. **Promote a tested commit to a Confirmed Release**:
   - Either push a tag (`git tag v1.0.0 && git push origin v1.0.0`), **or**
   - Run **Actions → Release → Run workflow** on that branch/commit with **`confirm_release = true`** and **`release_tag = v1.0.0`**.

---

## 4. Signing Secrets (for Signed APKs/AABs & Confirmed Releases)

Configure these GitHub Repository Secrets:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Base64 of your upload/release `.jks` keystore (`base64 -w0 keystore.jks`) |
| `KEY_ALIAS` | Key alias inside the keystore |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password |

---

## 5. Useful Device Debug Commands

```bash
# Install debug build
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Check notification listener registration
adb shell dumpsys notification | grep -A5 com.noticifia.app

# Inspect database schema on a debug build
adb shell run-as com.noticifia.app sqlite3 databases/notification_vault.db ".schema"

# Clear app data
adb shell pm clear com.noticifia.app
```
