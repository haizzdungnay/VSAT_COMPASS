# Android Release Runbook

> Phiên bản hiện hành: `android/v0.4.0` (`versionCode = 4`) | Backend & Web Admin: `v1.3.0`

## Scope

- APK release track is **independent** from the backend runtime release track.
- Backend & Web Admin tags use `v1.3.0` (cycle `v1.x.x`).
- Android APK tags use `android/vX.Y.Z` (hiện tại `android/v0.4.0`, `versionCode = 4`).
- First APK target was `android/v0.1.0`; `android/v0.2.0` added production configs & Admission/Audio UI; `android/v0.3.0` completes offline audio `.vsa` AES-128-GCM & `startLockTask()` Kiosk mode; `android/v0.4.0` removes client-side scoring in favor of server-side re-scoring, enforces V-SAT 2026 formats, and routes permanent `4xx` sync failures to DLQ.

---

## Prerequisites

- JDK 17+
- Android SDK 36
- Gradle wrapper from repo (`./gradlew` or `gradlew.bat`)
- Release keystore available locally

### PKCS12 Keystore Note (JDK 9+)

Android Studio's bundled JBR uses JDK 17+ which defaults to PKCS12 keystore format.
PKCS12 requires that `keyPassword` equals `storePassword` — the key-entry protection
always derives from the store password. Use the **same password** for both
`storePassword` and `keyPassword` in `keystore.properties`.

---

## One-Time Keystore Generation

Run once to generate the release keystore. The release keystore may be placed at the
repo root (`vsat-release.keystore`). It is covered by `.gitignore` (`*.keystore`
rule). Never run `git add -A` without checking that no keystore file appears in the
staged set.

```
keytool -genkey -v -keystore vsat-release.keystore -alias vsat -keyalg RSA -keysize 2048 -validity 10000
```

> **WARNING:**
> - Do **not** commit the keystore to version control.
> - Back up the keystore securely (e.g., password manager, encrypted storage).
> - **Losing the keystore** means future APK updates signed with the same key are not possible.
>   If the keystore is lost, a new key must be generated and all users must reinstall the APK.

---

## keystore.properties Setup

1. Copy `keystore.properties.example` to `keystore.properties` at the repo root:

   ```
   cp keystore.properties.example keystore.properties
   ```

2. Fill in the values:

   ```properties
   storeFile=<path-to-keystore-outside-repo>
   storePassword=<your-keystore-password>
   keyAlias=vsat
   keyPassword=<your-key-password>
   ```

3. `keystore.properties` is listed in `.gitignore` and will **not** be committed.

---

## Build Command

From the repository root:

```bash
cd <repo-root>
./gradlew assembleRelease
```

**Windows alternative:**

```bat
gradlew.bat assembleRelease
```

Release APK output: `app/build/outputs/apk/release/app-release.apk`.
This file is gitignored and should NOT be committed to git.
Distribute via direct file transfer (sideload) to test devices.

If `keystore.properties` is missing, the release build type will not have a signing config wired.
Gradle sync and debug builds will still work without `keystore.properties`.

---

## Output APK

```
app/build/outputs/apk/release/app-release.apk
```

---

## Versioning Convention

| Field | Convention |
|-------|------------|
| `versionCode` | Increments by 1 for each Android release |
| `versionName` | Follows semver without prefix, e.g. `0.3.0` |
| Git tag | `android/vX.Y.Z`, e.g. `android/v0.3.0` |
| Backend tags | `v1.2.0` — remain separate from Android tags |

Current values: `versionCode=4`, `versionName="0.4.0"`.

---

## Sideload Distribution

Transfer the APK to a device and install:

**Via ADB:**

```
adb install -r app/build/outputs/apk/release/app-release.apk
```

**Manual transfer:**

1. Transfer the APK to the device (USB, cloud storage, etc.).
2. On the device, enable **Install from unknown sources** in Settings.
3. Open the APK file to install.

---

## Future Play Store Path

Google Play Console internal testing track setup is **deferred** until the app reaches a
feature-complete stage. This is not required for the first sideload APK distribution.

See the project roadmap in `docs/NEXT_PHASE_IMPLEMENTATION_PLAN.md` and `CHANGELOG.md` for the APK Release Track status.
