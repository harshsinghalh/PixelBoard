# PixelBoard with TinyASR · Preview checks

This fork adds a separate offline dictation route inside the original PixelBoard IME. Leave the new switches off to keep the regular toolbar, voice control and theme. The standard microphone still follows your original voice settings.

[Candidate source](https://github.com/harshsinghalh/PixelBoard/commit/21853cfb8a82a0a7036f19616dbd61ffa769ae37) · [GitHub Actions test run](https://github.com/harshsinghalh/PixelBoard/actions/runs/53123807372)

## Latest Android result

The [Android 14 emulator run](https://github.com/harshsinghalh/PixelBoard/actions/runs/53150823204) verified the published APK by SHA-256 and signature before installing it. Both synthetic utterances reached the test app through PixelBoard's own input service. The second transcription had two word substitutions, so **the accuracy check failed**. The test still requires both phrases to match.

| Synthetic input to the emulator microphone | Text inserted by TinyASR | Result |
| --- | --- | --- |
| Hello world. | Hello world! | Both words correct, punctuation changed |
| The quick brown fox jumps. | The quick round such jumps. | Two incorrect words |

The test played the first example at 48 kHz stereo and the second at 16 kHz mono, opening a fresh editor for each. The phrases and sample rates both changed, so this test cannot isolate the cause of the errors. It did not type either phrase into the editor. The regular keys delivered 20 letters from 20 taps. The shortcut disappeared in the password field and the crash log was empty.

The emulator translated ARM64 on an x86-64 host. It took about 9 and 15 seconds to start recording. The test read back each result about one minute after tapping Done, including the wait for keyboard restoration and UI automation. These are slow emulator timings. Actual phone speed and microphone accuracy are unknown. Keep a second keyboard available when testing.

## Package checks

The build checks the Google-signed Gboard 18.8.4 input and uses PixelBoard 1.4.3's own patch and signing workflow. The app package is `com.akshaykadam.pixelboard`. The Android input service is `com.android.inputmethod.latin.LatinIME`. Both are the same as upstream.

The [public APK](https://github.com/harshsinghalh/PixelBoard/releases/download/pixelboard-1.4.3-tinyasr-preview1/PixelBoard-1.4.3-TinyASR-arm64.apk?download=1) matches the candidate byte for byte in an [unauthenticated download check](https://github.com/harshsinghalh/PixelBoard/actions/runs/53125618209). It has 196,908,791 bytes. Its SHA-256 is `456c7d282cd860d601bb0fe2ffef88b80a8eac2437c8f31d37225a80f745b03a`.

The signed package passed APK signature verification, 16 KB ZIP alignment, checks for the original settings and voice hooks, and checks for the bundled models. All 139 files under the original assets directory and all 17 upstream native libraries are byte-identical to the published PixelBoard 1.4.3 release. TinyASR adds one ARM64 library. There are no additional Android permissions.

The fork uses its own development signing identity. Android requires matching signing identities for an in-place update. Keep a backup of important settings. The upstream [build script](../build.sh) leaves its updater disabled with this signing identity. The [settings patch](../pixelboard-patches/patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/shared/GboardPatchesSettingsPatch.kt) also excludes the APK sharing row and its icon in that case. Share the GitHub link instead.

## Host and speech tests

| Test | Result |
| --- | --- |
| Real CPU recognition via JNI | 100 repeated sessions of a single synthetic English phrase using 20–100 ms chunks, with 1,800 reference words in total. No word edits after stripping punctuation in this run. |
| Long stream | 30 minutes of audio passed through one session, with a short speech segment and silence in each minute. All 30 segments committed. The input was fed faster than real time. |
| Voice activity | Two seconds of silence in each of seven language modes produced no text on the emulated ARM64 engine. |
| Editing and visuals | 1,000 transcript cases, 10,000 meter frames, 1,000 scene changes and 10,000 simulated swipes passed. |
| Android simulation | Nine tests passed, including original microphone and key listeners, offset key geometry, full-height windows, settings, cancel, password switching, transcription into a simulated editor and reconstruction of a damaged cache. |
| ARM64 code | The packaged JNI library loaded with Android 11 runtime libraries under QEMU. A native test harness supplied PCM and JNI array callbacks. It returned the expected English test phrase and produced text in Hindi, Marathi and Urdu. |

The repeated phrase is a regression test. It does not establish general speech accuracy. Three of five synthetic English voices produced the expected phrase. Two voices produced no transcript with the default input. Signal adjustments gave unreliable words. No relaxed speech threshold or automatic cloud fallback was added.

### Recorded speech

Each language below has two short [FLEURS](https://huggingface.co/datasets/google/fleurs) recordings. Each was decoded on the CPU in the chosen language and scored against the reference after Unicode normalization and punctuation removal. Word edits count insertions, deletions and substitutions.

| Language | Reference words | Word edits |
| --- | ---: | ---: |
| English | 48 | 6 |
| Spanish | 48 | 2 |
| Italian | 42 | 2 |
| Portuguese | 49 | 4 |
| Hindi | 57 | 7 |
| Marathi | 34 | 6 |
| Urdu | 64 | 11 |

The Spanish and Italian checks used the pinned streaming C API directly with the Latin language pack, 20 ms frames and a 400 ms silence tail. The other five used the desktop JNI adapter. These 14 clips are a small functional check. Dictation accuracy depends on the speaker, microphone, background noise and chosen language.

### Orb rendering

I extracted the three Orb files from the public APK and loaded them with external requests blocked in desktop Chromium at 340 × 246. The WebGL 2 canvas rendered the original space scene and the white surface highlights in response to simulated voice levels. Four horizontal pointer swipes advanced through Liquid Voice, Galactic Core, Quantum Pulse and back to Singularity. After another 30.5 seconds the scene had advanced to Liquid Voice. No shader or JavaScript errors were reported. The Android emulator showed the simpler native meter. The full shader still needs a hardware-accelerated Android WebView check.

## Device coverage

GitHub built and signed the candidate and its desktop and simulated Android test job passed. The first emulator jobs failed. Android 13's current SDK images advertised only x86-64, and Android 14's initial test timed out while the cold model was still preparing. Follow-up runs used the same signed file verified by SHA-256.

On Android 14 with ARM64 translation, the original LatinIME registered and committed 20 letters from 20 taps. The original Advanced settings page displayed the existing Rambler switch and the new TinyASR control. The optional Graphite theme and separate offline shortcut were visible together. Disabling the styling restores the previous key backgrounds in the geometry tests.

### Earlier Android 14 input checks

| Test | Observation |
| --- | --- |
| [Public APK and permissions](https://github.com/harshsinghalh/PixelBoard/actions/runs/53125802467) | Listening opened and the shortcut disappeared in a password field. The first virtual sound played after recording ended. |
| [Host audio routing](https://github.com/harshsinghalh/PixelBoard/actions/runs/53126599761) | Android was recording during playback, but the virtual source had no consumers and the job timed out before reading the editor. |
| [Cold start](https://github.com/harshsinghalh/PixelBoard/actions/runs/53149170113) and [retry](https://github.com/harshsinghalh/PixelBoard/actions/runs/53149619668) | Android reported an open input view despite a blank keyboard area. The test now checks two frames for visible keys and still requires all 20 characters. This only changes the test. |
| [Emulator microphone](https://github.com/harshsinghalh/PixelBoard/actions/runs/53150086566) | The public build accepted all 20 taps. The meter responded to a synthetic “Hello world.” and the status changed to Finishing. The ordinary keyboard returned and password protection passed. No transcript reached the editor. The ARM64 library recognized the recorded phrase in isolation. |

### Other Android versions

On [Android 13 with an older ARM-capable Google system image](https://github.com/harshsinghalh/PixelBoard/actions/runs/53124582726), all 20 taps reached the editor, then the decoder process aborted in the native translation layer while opening settings. TinyASR had not been enabled. This is a failed compatibility test, and there is no verified physical Android 13 result.

On an Android 11 x86 emulator with ARM translation, the stock decoder thread crashed during typing. I reproduced the same failure with the [unchanged PixelBoard 1.4.3 release](https://github.com/Akshayykadam/PixelBoard/releases/tag/1.4.3) in a [control run](https://github.com/harshsinghalh/PixelBoard/actions/runs/53123304617). TinyASR was off. Avoid relying on that emulator for this ARM64 app.

Physical phone microphone capture, OEM-specific behavior, live Google Rambler service access, account-backed writing features, and upgrades between signing keys remain unverified. Use this as a preview.
