# PixelBoard with TinyASR · Preview checks

This fork adds a separate offline dictation route inside the original PixelBoard IME. Leave the new switches off to keep the regular toolbar, voice control and theme. The standard microphone still follows your original voice settings.

[Candidate source](https://github.com/harshsinghalh/PixelBoard/commit/21853cfb8a82a0a7036f19616dbd61ffa769ae37) · [GitHub Actions test run](https://github.com/harshsinghalh/PixelBoard/actions/runs/53123807372)

## Package checks

The build checks the Google-signed Gboard 18.8.4 input and uses PixelBoard 1.4.3's own patch and signing workflow. The app package is `com.akshaykadam.pixelboard`. The Android input service is `com.android.inputmethod.latin.LatinIME`. Both are the same as upstream.

The candidate has 196,908,791 bytes. Its SHA-256 is `456c7d282cd860d601bb0fe2ffef88b80a8eac2437c8f31d37225a80f745b03a`.

The signed package passed APK signature verification, 16 KB ZIP alignment, checks for the original settings and voice hooks, and checks for the bundled models. All 17 upstream native libraries are byte-identical to the published PixelBoard 1.4.3 release. TinyASR adds one ARM64 library. There are no additional Android permissions.

The fork uses its own development signing identity. Android requires matching signing identities for an in-place update. Keep a backup of important settings. The official in-app updater is unavailable on this build.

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
| Hindi | 57 | 7 |
| Marathi | 34 | 6 |
| Urdu | 64 | 11 |

These clips are a small functional check. Dictation accuracy depends on the speaker, microphone, background noise and chosen language. Spanish, Italian and Portuguese have model loading and silence checks only.

## Device coverage

GitHub built and signed the candidate and its desktop and simulated Android test job passed. The first emulator jobs failed. Android 13's current SDK images advertised only x86-64, and Android 14's initial test timed out while the cold model was still preparing. Follow-up runs used the same signed file verified by SHA-256.

On Android 14 with ARM64 translation, the original LatinIME registered and committed 20 letters from 20 taps. The original Advanced settings page displayed the existing Rambler switch and the new TinyASR control. The optional Graphite theme and separate offline shortcut were visible together. Disabling the styling restores the previous key backgrounds in the geometry tests.

On [Android 13 with an older ARM-capable Google system image](https://github.com/harshsinghalh/PixelBoard/actions/runs/53124582726), all 20 taps reached the editor, then the decoder process aborted in the native translation layer while opening settings. TinyASR had not been enabled. This is a failed compatibility test, and there is no verified physical Android 13 result.

On an Android 11 x86 emulator with ARM translation, the stock decoder thread crashed during typing. I reproduced the same failure with the [unchanged PixelBoard 1.4.3 release](https://github.com/Akshayykadam/PixelBoard/releases/tag/1.4.3) in a [control run](https://github.com/harshsinghalh/PixelBoard/actions/runs/53123304617). TinyASR was off. Avoid relying on that emulator for this ARM64 app.

Physical phone microphone capture, OEM-specific behavior, live Google Rambler service access, account-backed writing features, and upgrades between signing keys remain unverified. Use this as a preview.
