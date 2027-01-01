# PixelBoard Liquid Glass and offline voice typing

This branch targets the ARM64 PixelBoard 1.4.3 Android release, built on Gboard 18.8.4. The fork retains the original release's Android 10 minimum and native architecture. It is a development build with its own signing identity. It uses the existing PixelBoard package name, so an official build signed with another key cannot be updated in place. Use a test device without that package to avoid losing keyboard data.

## Try it

1. Enable PixelBoard in Android's on-screen keyboard settings and choose it as your input method.
2. In PixelBoard settings open the keyboard appearance section. Liquid Glass is on by default. Pick Light Sky or Midnight Aurora, switch on Pitch Black AMOLED, or enable Reduce transparency for opaque caps. Turn Liquid Glass off to return to the host theme.
3. In the voice section enable **TinyASR offline dictation**, grant the requested microphone permission and pick a language. Enable the keyboard's voice typing key if it is hidden. TinyASR uses its slot, so a layout without that slot will have no offline button. Turn TinyASR off to restore the usual microphone.
4. In an ordinary text field tap the waveform. Read the partial result below the Orb. Final phrases go to the editor automatically. Done drains the audio queue and finalizes. Cancel discards unfinished audio and leaves previously committed phrases intact. Changing editor or hiding the IME ends the session. Password, numeric and phone fields cannot start local recording.
5. Swipe horizontally to switch scenes. A slower drag rotates the globe. Pinch to zoom and tap a celestial object to explore. The scene timer restarts after a swipe. Turn off Cosmos Orb to use the compact native meter.

**Language coverage.** English, Spanish, Italian and Portuguese share one pack. Hindi, Marathi and Urdu share a second. Pick one language at a time. On first use the app expands the requested pack and Silero VAD into private, non-backup storage. Leave about 85 MB free for both unpacked packs. Both packs are bundled in the APK. Changes to the active language take effect on the next recording.

**Privacy.** Local recording uses one 16 kHz mono AudioRecord and one worker for the native recognizer. Bounded buffering stops capture if the device cannot keep up. No microphone stream or transcript is saved to disk by this integration. The WebView receives two meter values only. It has no JavaScript interface, file access, content access or network access. PixelBoard's other features, its host, and the app receiving text have their own network and storage behavior. This is not an offline guarantee for the entire host app.

## Rebuild

Use Linux x86_64, JDK 21, Python 3.11+, curl, unzip, Rust 1.89.0 with the aarch64-linux-android target, Android SDK platform 36, build tools 36.0.0 and NDK r27d. Export JAVA_HOME, ANDROID_HOME and ANDROID_NDK_HOME. Run from the checkout root.

```sh
rustup target add aarch64-linux-android
bash liquid/build.sh
bash liquid/tests/run.sh 2
```

The APK and SHA-256 receipt appear in liquid/build. The first build fetches the SHA-256-pinned release, Rust source, models, Three.js r160 and licenses. Subsequent builds reuse verified inputs. The original release supplies Android resources, generated settings catalogs, host code and native libraries. The script recompiles the two changed PixelBoard class families and the new glass package with javac and D8. It merges those classes with the original primary DEX using the repository's dexlib2 dependency. The compile-only resource symbols stay out of the APK. The script then bundles local assets and the ARM64 Rust/JNI library, aligns the package and signs with a development key. Keep the private liquid/build/development.jks and its password file for your own test upgrades. Never publish either file.

The upstream root build.sh and prebuilt .mpp files do not package the new assets or native library. Use **liquid/build.sh** for this variant. No stock APK, model binaries, third-party JavaScript bundles, private keys or generated APKs are in this source commit.

## Tests

See [test results](TEST_RESULTS.md) for the scope of the development checks. The host suite needs Linux, GCC, Node 24 and FFmpeg with the flite filter. It generates a short synthetic English utterance, runs it through the same JNI adapter as Android and exercises all seven languages with silence. To repeat the long stress tests run

```sh
STREAM_MINUTES=60 bash liquid/tests/run.sh 500
```

The continuous session feeds a 5.34-second utterance followed by silence each minute, as fast as the host will process it. It is not one hour of microphone capture. The deterministic JavaScript suite tests the scene clock and synthetic pointer events. Android graphics tests in tests/view use JUnit 4.13.2, Robolectric 4.18.1 with API 37 and native graphics. They exercise real Android drawing classes and a fixture key. The fixture is separate from the app.

For a disposable test device only, build the two-field probe with bash liquid/tests/device/build.sh. After installing the main package and selecting its keyboard, install liquid/build/device/Editor.apk and launch org.pixelboard.probe/.Editor. Verify that the normal input takes typed and dictated text, the password field has no TinyASR button, and dismissing the keyboard releases the microphone. Check voice permission denial, switching apps, rotation, repeated starts and audio interruptions on a real ARM64 phone before any production release.

## Design and compatibility

The existing extension uses Android Views. A shared one-third-resolution keyboard backdrop feeds per-key Android RuntimeShader lenses on API 33+ with a tinted rim fallback for software drawing and earlier devices. The design samples the keyboard's generated colors, never the app under it. The original key hit targets, gestures, text layout and keyboard languages are inherited. The WebGL scene extends the supplied Cosmos Orb with Singularity, Liquid Voice, Galactic Core and Quantum Pulse. White caustics respond to smoothed amplitude and spectral energy. Low-RAM and reduced-motion devices use a native meter. See NOTICE for credits and upstream sources.

The optional `PaletteTest` uses an Android Canvas and the production deck and key drawables on a fixed layout. Set the test JVM property `-Dglass.preview=preview.png` to save the four software-rendered examples. They illustrate the themes without claiming to capture a particular device or hardware lens.
