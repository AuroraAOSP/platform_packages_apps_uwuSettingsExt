# Gradle development build

The Soong build remains the source of truth for system images. The Gradle build reuses the
production sources and includes `uwu-sdk/uwuCompose` as the `:uwu-compose` source module for
Android Studio indexing and Compose previews.

Before the first Gradle sync, build the matching platform artifacts and copy their compile-time
stubs:

```bash
m framework-minus-apex SettingsLib SettingsLibCollapsingToolbarBaseActivity
./pull-system-libs.sh
```

Then open this directory in Android Studio or build the development APK:

```bash
./gradlew :app:assembleDebug
```

The script also packages the SettingsTheme implementation needed by standalone Gradle APKs at
runtime. The debug application ID is `org.uwuaosp.settingsext.dev`. It is not a privileged app and cannot
exercise features that require the platform certificate or `WRITE_SECURE_SETTINGS`. The Gradle
build consumes SettingsLib theme resources directly from the surrounding AOSP checkout, so this
directory must remain at `packages/apps/uwuSettingsExt`.

## Minified release APK

```bash
ANDROID_HOME=/mnt/sda1-mount/android-sdk ANDROID_SDK_ROOT=/mnt/sda1-mount/android-sdk ./gradlew :app:assembleRelease
```

The release variant enables R8 code optimization/obfuscation, optimized resource shrinking, and
omits dependency metadata and Android Studio tooling. It preserves supported languages and densities.
The APK is written to `app/build/outputs/apk/release/app-release.apk`; retain the matching
`app/build/outputs/mapping/release/mapping.txt` when diagnosing obfuscated crashes.

Release deliberately uses Gradle's standard **debug keystore** but remains non-debuggable. Its
application ID is `org.uwuaosp.settingsext`, unlike the `.dev` debug variant. The signature does not
match the platform-signed system app, so this APK cannot update that app in place and does not grant
platform signature permissions. The Soong build continues to use the platform certificate.
