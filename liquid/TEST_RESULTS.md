# Liquid Glass development checks

The first full-host experiment installed on Android 11 and was selected as the active IME, then the app exited because the published release did not recognize the development certificate. The emulator also logged a native decoder crash under ARM translation. That experiment must not be installed. The current build packages a separate test keyboard with the shared features and keeps the host source integration for a maintainer build.

These results describe tests for the shared code and preview. They do not establish recognition accuracy, battery use, sustained frame rate or stability on a physical Android phone.

| Check | Observed result |
| --- | --- |
| Preview APK | Android v3 signature verification and 16 KiB ZIP alignment are required during packaging. Minimum API 29. |
| DEX | Resolved cross-component type, method and field references between rebuilt and retained extension classes, including inherited SDK methods. |
| English TinyASR via desktop JNI | 500 successful open, stream, finish and release cycles. Each returned a partial hypothesis and a final result containing “keyboard”. Tested five buffer sizes. 2,670 seconds of repeated synthetic speech processed in 750.9 seconds. |
| Continuous desktop session | One hour of PCM input in 188.3 seconds. A synthetic utterance followed by silence every minute produced 60 commits. |
| Language selection | All seven choices initialized and emitted no words on the silence fixture. The unsupported code was rejected. Separate synthetic speech smoke checks are detailed below. |
| Text and meter | 1,000 transcript sequences, 10,000 spectral frames, silence decay and field exclusions passed. |
| Android graphics | Two Robolectric API 37 native graphics tests passed. The lens compiled, software drawing covered four appearances and 4,000 press states, and 1,000 layout requests preserved the key background instance. The fixture retained its geometry, listener, padding and original style on restoration. |
| Android recording simulation | The Robolectric AudioRecord fixture ran the actual recording loop and native desktop recognizer. The English phrase returned 10 partial results and one complete sentence. Overlapping capture was refused. 20 cancellation cycles ended both worker threads without emitting words. |
| Android palette render | A fourth JVM test rendered 132 keycaps across four example boards with the production drawables, and verified a change in color inside a key for each theme. |
| Orb | 1,000 timed scene changes and 10,000 synthetic swipes passed. Pinch, vertical drag, cancellation and voice decay were checked. The local HTML also rendered in Chromium WebGL. |

## Speech quality observations

The first CI run to reach recognition transcribed the 18-word Flite fixture with one substitution (“keybard” for “keyboard”). The original single-word check failed for that output. The regression test now reports word-level edit distance on the entire normalized sentence. Each repeated phrase must stay within two edits of the 18 expected words and must produce partial results. A one-word result containing “keyboard” fails this test.

An exploratory desktop run passed one short eSpeak NG greeting per language through the same JNI adapter. All seven returned text. English matched the sample. Spanish and Portuguese had minor omissions. Urdu omitted the end, Italian changed the second sentence, Hindi lost most of the intended meaning and Marathi returned only the greeting. The voices are synthetic and the samples are too short to estimate human speech accuracy. Check dictation before sending text, particularly for Hindi and Marathi.

## Remaining device checks

Test the signed APK on a spare ARM64 device before relying on it. Use the test editor described in [the guide](README.md) with a normal and a password field. Test recording, interruptions, backgrounding, input switching, WebView initialization, low-memory fallback and sustained typing. Verify touch targets, text contrast and the AGSL lens on an Android 13+ GPU. Measure heat and frame timing on representative devices. The desktop recognition and graphics suites cannot substitute for these checks.
