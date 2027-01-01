# PixelBoard 1.4.3 with optional TinyASR

This branch uses the original PixelBoard app ID, keyboard service, layouts, launcher, toolbar and settings. It adds controls to the existing Advanced settings screen. All three additions start off. No second keyboard service or setup app ships in the APK.

## Use the original keyboard

Keep typing with the original keyboard and microphone. To select Rambler, open **PixelBoard Settings → Voice typing → Dictation type → Rambler**. Availability still depends on the original voice service, device and language. TinyASR works independently.

## Enable the optional features

| In Advanced settings | What changes |
| --- | --- |
| Rambler & Voice → TinyASR offline dictation | Allow microphone access. A separate TinyASR row appears above the keyboard in ordinary text fields. Tap the row to start recording. |
| Rambler & Voice → TinyASR language | Choose English, Hindi, Marathi, Urdu, Spanish, Italian or Portuguese before speaking. One language is active at a time. |
| Rambler & Voice → Cosmos Orb | Swipe horizontally over the surface or let the four looks advance every 30 seconds. Speech controls the white highlights. A native meter is used if WebGL is unavailable or motion is disabled. |
| UI & Keyboard → Liquid Glass | Apply Graphite with mint highlights, Light Sky, or Midnight Aurora. Pitch Black AMOLED, reduced transparency and key motion are separate controls. Turn Liquid Glass off to restore the underlying theme. |

**Done** flushes the last words. **Cancel** discards speech still in progress. Words already inserted remain in the editor. The original microphone keeps its regular behavior. TinyASR avoids password, numeric, locked and fullscreen fields. If the shortcut disappears, check Android microphone access, reopen the editor and try an ordinary text field.

The speech engine and the two language packs ship inside the APK. Each model is unpacked in the app's private no-backup storage on first use. The worker verifies cached files and replaces corrupted copies. Audio stays in memory. Only normalized volume and frequency information reaches the local Orb page. This integration does not change network permissions or the behavior of PixelBoard's own connected features. Check important words before sending, especially in mixed-language speech.

## Compatibility and signing

TinyASR requires 64-bit ARM Android 10 or newer. Android 14 is the primary test target. Android 11 and 13 x86 emulators with ARM translation had native decoder crashes. Review the [compatibility checks](../docs/tinyasr-validation.md) before installing. This fork uses the normal PixelBoard development signing process. It cannot update an installation signed with a different key. Back up your own settings before making changes to an existing installation. PixelBoard’s own development build excludes both the official updater and the in-app APK sharing shortcut. Use the [GitHub release](https://github.com/harshsinghalh/PixelBoard/releases/tag/pixelboard-1.4.3-tinyasr-preview1) to share this preview. A fresh CI build uses an ephemeral signing key, so retain a private local signing identity for consistent updates.

## Build and verify

The tested build tools are Linux, JDK 21, Python 3.11+, Android SDK 36 with build tools 36.0.0, NDK 27.3.13750724 and Rust 1.89 with the aarch64-linux-android target. The test suites also use Node 24, GCC and FFmpeg with Flite.

```sh
bash liquid/build.sh
STREAM_MINUTES=5 bash liquid/tests/run.sh 40
bash liquid/tests/view/run.sh
```

The build checks the exact SHA-256 of every downloaded input in [inputs.sha256](inputs.sha256), verifies both stock app signers, and checks the upstream patcher and extension bundle. You can prepopulate liquid/build/deps with matching inputs. See [fetch.py](fetch.py) for sources and [NOTICE](NOTICE) for credits.

The script recompiles the two extended Java classes and the new feature code. It replaces only the extension DEX in a working copy of the 1.4.3 patch bundle. The official build script runs in an isolated directory with the compatible 18.8.4 settings. Three missing ARM64 libraries are restored from the matching verified PixelBoard release before alignment and signing. The output check covers the signing certificate, the original IME, voice and writing patches, all 17 native libraries, permissions, language models and Orb resources.

The signed APK and checksum are in liquid/build. The project ships no signing keys. The original build script and checked-in patch bundle remain unchanged.

The host tests use synthetic audio and a simulated Android editor. The disposable emulator test selects the actual PixelBoard input method and checks whether taps commit text. Neither test measures microphone accuracy or performance on a physical phone.
