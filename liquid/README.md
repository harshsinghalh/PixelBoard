# PixelBoard Liquid

This branch contains two related builds.

* The **PixelBoard 1.4.3 source integration** connects Liquid Glass to PixelBoard’s key and settings callbacks. Its code is compiled and checked against the pinned 1.4.3 release. The published application rejects development signatures on startup. A full integrated distribution needs a supported build signed by its maintainer. Do not install the older re-signed experiment from failed workflow runs.
* **PixelBoard Liquid Preview** is a separately installable Android keyboard in this fork. It runs the same glass drawables, microphone controller, recognition worker, language packs and Cosmos Orb, with its own English QWERTY layout. It does not contain the Gboard host, word prediction, glide typing or PixelBoard’s writing assistant. The official PixelBoard keyboard can remain installed.

## Try the preview

1. Install `PixelBoard-Liquid-1.4.3-preview1.apk` on an Android 10+ ARM64 or x86-64 device. Launch **PixelBoard Liquid**, enable the input method in Android settings, return to the app and choose it. Use the text field to try the keyboard. The keyboard icon switches input methods. The gear opens setup.
2. Choose Midnight Aurora or Light Sky. Turn on Pitch Black AMOLED for a black backdrop, or Reduce transparency for opaque keys. Select a motion profile for release highlights.
3. Enable **TinyASR offline dictation**, allow microphone access and choose a language. In a regular text field, tap the waveform. The first session expands bundled assets into private storage. Leave about 85 MB free for both packs. No network connection is required.
4. Read the interim result below the Orb. Final phrases go to the current editor. Done drains and finalizes. Cancel discards unfinished audio and leaves already committed phrases intact. Hiding the keyboard or changing editors stops recording. Local dictation is unavailable in password, phone and numeric fields.
5. Swipe horizontally to change scenes or wait 30 seconds for the next one. Drag slowly to rotate and pinch to zoom. Turn off Cosmos Orb to use the native level meter. Low-memory, reduced-motion and unsupported graphics configurations also use the meter.

The language packs cover English, Spanish, Italian, Portuguese, Hindi, Marathi and Urdu. The manual keyboard uses Latin characters. See the [test report](TEST_RESULTS.md) for limitations in the synthetic speech checks. Always review dictated text.

## Design and data handling

The keyboard uses one shared backdrop rendered at a third of the view dimensions. Android 13+ hardware rendering adds refraction through an AGSL lens per key. Software rendering and earlier devices use tinted gradients and rims. The backdrop is generated locally without sampling editor content. The supplied Cosmos Orb HTML retains the original scene. A local module adds four looks and moving white highlights driven by voice amplitude and spectral energy.

The preview requests only microphone permission. One recorder captures 16 kHz mono PCM with a bounded queue. Neither recordings nor transcripts are written to disk by the keyboard. The isolated WebView receives only two level values. Its local asset handler serves the HTML, Three.js and the shader module. The keyboard checks one preceding character for spacing. The app that receives your text controls its own storage and network behavior.

## Rebuild and test

Use Linux x86-64, JDK 21, Python 3.11+, curl, unzip, Rust 1.89.0, Android platform 36, build tools 36.0.0, NDK r27d, GCC, Node 24 and FFmpeg with Flite. Set JAVA_HOME, ANDROID_HOME and ANDROID_NDK_HOME. From the checkout root run

```sh
rustup target add aarch64-linux-android x86_64-linux-android
bash liquid/build.sh
bash liquid/tests/run.sh 10
bash liquid/tests/view/run.sh
```

The output is under `liquid/build/`. The first run downloads checksum-pinned dependencies. The extension check compiles the two changed class families and the glass package against Android, and checks their DEX references against the release. The APK build includes only the independent IME, shared extension classes, local assets and the two native libraries. It does not re-sign the published app. Keep the development keystore and password private for future updates. Each Actions run uses a separate test key, so differently signed preview builds do not install over one another.

The JVM suite uses Robolectric 4.18.1 and Android API 37 with native graphics. It also renders `PixelBoard-Glass-Preview.png` from the real drawables on a fixed example layout. For a longer desktop stress run use `STREAM_MINUTES=60 bash liquid/tests/run.sh 500`. The hour of simulated input alternates one 5.34-second utterance with silence every minute. The CI device check runs on an isolated Android 11 emulator using an ordinary editor and a password field. Test microphone capture, backgrounding, rotation, touch targets, thermal behavior and GPU rendering on a physical device before any production release.

Full PixelBoard builds use the project's own release tooling and signing requirements. The source changes are in the existing Android Views extension. The preview shares the renderer and speech classes directly. No upstream verification checks are changed.
