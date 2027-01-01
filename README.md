# Quest Library Backoff 1.1.1

[Download v1.1.1](https://github.com/KeisXR/quest-library-backoff/releases/download/v1.1.1/QuestLibraryBackoff.apk) · [日本語](README.ja.md)

A Vector module for a rooted Quest 3 running without a Meta account. It slows down a user ID retry loop in the system bar and makes locally installed apps visible in the stock Navigator library.

## Compatibility

| Component | Tested build |
| --- | --- |
| Vector | 2.2 (3080) |
| Library (`com.oculus.panelapp.library`) | 1049.0.0.221.539 (723601519) |
| OCMS (`com.oculus.ocms`) | 1049.0.0.226.1665 (585115580) |

Each hook checks the size and CRC32 of its target's primary DEX and skips unfamiliar builds. An OTA may bring the symptoms back. The module uses in-process hooks and leaves the stock APKs intact. It does not grant purchase entitlements or sign you in.

## System apps in v1.1.1

The previous list came from Prism. This release rebuilds the list from the package manager on Quest 3 build `53145330044500520`. To inspect the same inputs on a headset, compare the package names from these commands.

```sh
adb shell pm list packages -s -e --user 0
adb shell cmd package query-activities --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
```

Ten enabled system packages had launcher entries. We excluded two Android UI packages, four apps already represented by stock tiles (Chats, Camera, Files, Settings), and a resource stub. Three packages had standalone launchers to add.

| App | Package | Activity |
| --- | --- | --- |
| Browser | `com.oculus.browser` | `.OculusLauncherActivity` |
| Gallery | `com.oculus.hzosgallery` | `.HzOSGalleryActivity` |
| Store | `com.oculus.store` | `.StoreActivity` |

This is a fixed snapshot. OCMS checks installation on the device. Sideloaded apps follow their existing rules. A visible Store tile does not enable signed-in services.

## Install

Make sure you can disable modules over ADB before modifying a system UI process. The APK uses the same Android debug key as v1.1 and has no launcher activity.

1. Download the APK and run `adb install -r QuestLibraryBackoff.apk`.
2. Enable **Quest Library Backoff** in Vector Manager. Select **Library** for the CPU fix and **OCMS** for local apps. Select both for the full module.
3. If you previously disabled Library, restore it with `adb shell pm default-state --user 0 com.oculus.panelapp.library`.
4. With Vector running, restart the OCMS process followed by Library. Press the Meta button and check **All** and **Unknown Sources**.

To undo, disable the module in Vector, run `adb uninstall dev.keixr.librarybackoff`, then restart both processes. The [Japanese guide](README.ja.md) also includes Vector CLI commands.

## What was tested

For v1.1.1, the selected packages were checked against the headset inventory. The JVM tests and APK signature verification passed. The UI and performance measurements below are from v1.1.

On one signed-out Quest 3, OCMS published 14 local entries after its initial scan. Navigator requested three regular entries including Browser and eleven unknown-source entries including RinCast. Both apps appeared in the headset. [QuestNavigatorMods](https://github.com/OrfiDev/QuestNavigatorMods) moves launchable apps into **All**, so only one item remained in **Unknown Sources**. UX Patcher and QuestNavigatorMods were enabled during testing.

| Metric with the menu closed | Earlier unpatched run | v1.1 |
| --- | ---: | ---: |
| Outgoing Library Binder transactions per second, all destinations | 6,398 | 0.99 |
| Library CPU, percent of one core | 25.71% | 0.07% |

These are separate runs of about 30 seconds each. Menu interaction raises traffic. The user ID provider waits one second on a worker thread when the ID is null or empty. To check activation, run `adb logcat -d -s QuestLibBackoff` just after startup. To measure a settled interval, open and close the menu, then run `python measure.py SERIAL --seconds 30` with the serial from `adb devices`. This needs Python 3 and root access via ADB.

Full reboot persistence, signed-in sync, the empty Store callback, and operation without the other two modules remain unverified.

## Build

On Windows, use JDK 17 (`JAVA_HOME`), Android SDK Platform 34, Build Tools 35.0.0 and an existing Android debug keystore. Run `powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\build.ps1`. The script verifies the compile-only Xposed API 82 dependency, runs JVM tests and checks the signature of `out/QuestLibraryBackoff.apk`. If your signing key differs, uninstall the published build before installing your own.

## License

Quest Library Backoff is available under the [MIT License](LICENSE). Copyright (c) 2027 KeisXR.
Prism and other third-party projects retain their own licenses.

## Credits

Thanks to MIXIDtheSilly for [Prism’s investigation](https://github.com/MIXIDtheSilly/Prism/blob/ae6b15429bb977a715cd90337f5a95a5e1a07364/docs/m1-progress.md#L312-L323). Prism’s [OCMS changes and user ID retry fix](https://github.com/MIXIDtheSilly/Prism/blob/ae6b15429bb977a715cd90337f5a95a5e1a07364/tools/compat.py#L179-L388) inspired the Java hooks for publishing local apps and slowing system bar retries. The current system app selection comes from the headset inventory above.
