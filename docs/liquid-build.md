# PixelBoard Liquid build notes

[Preview setup](../liquid/README.md) · [Engine and rendering checks](../liquid/TEST_RESULTS.md) · [Android 11 build and test](https://github.com/harshsinghalh/PixelBoard/actions/runs/53088819952)

## Tested preview binary

The download in the linked Actions run is a development build of the independent keyboard. GitHub retains the APK for 14 days. The app ID is `com.harshsinghalh.pixelboard.liquid`. The APK can coexist with PixelBoard. Each automated build has a different development signing key, so a new build may require removing the previous **preview** first. Removing it clears its settings and unpacked model copies. Keep the official keyboard installed.

| Item | Value |
| --- | --- |
| File | `PixelBoard-Liquid-1.4.3-preview1.apk` |
| Size | 68,650,413 bytes |
| SHA-256 | `33815d91e194f4cd6fad499cad55801fd63c5e01dc9f36bbc8e3fc45794610f3` |
| Minimum version | Android 10 on ARM64 or x86-64 |
| Android 11 emulator | 20 touchscreen taps produced 20 characters. The keyboard opened the Orb in listening mode. The crash log was empty. |

An additional five desktop processes ran 100 recognition sessions each. Together with the earlier 500 sessions this makes 1,000 passes over the same 5.34-second synthetic English fixture. This is a repeatability check. It cannot measure accuracy on different speakers. See the speech observations before using dictation, especially in Hindi and Marathi.

## Building a full host from source

This branch adds an opt-in `--liquid` option to PixelBoard's existing stock-input build. It requires a supported **original ARM64 Gboard input**, the patch project's Gradle package access, the [preview toolchain](../liquid/README.md) and the project's normal signing setup. It cannot take an already published PixelBoard release as the stock input. Leave release keys in the maintainer's signing environment.

```sh
bash build.sh --liquid input/gboard.apk
```

This option recompiles the patch bundle from the changed extension sources. It verifies the pinned dependencies, builds the ARM64 TinyASR JNI library and includes both packs, VAD, Orb renderer and licenses before the usual resource alignment and signing steps. The ordinary offline build without the flag still uses the existing patch bundle. The build rejects mismatched ABIs and duplicate Liquid entries. Use the normal PixelBoard release checks and test the result on a spare ARM64 phone before distribution.

The current integration has been compiled against the published 1.4.3 release and checked for DEX linkage. All 11 ARM64 assets and library entries were compared byte for byte against the tested preview in a separate signing fixture. The complete stock-input host build and installation remain unverified. An earlier experiment using the published host with a development signature failed at startup. Do not install that experiment.

To run the standalone payload checks after building the preview, use `python3 -B tests/test_liquid_payload.py -v`. The checks use an in-memory fixture and leave the APK untouched.
