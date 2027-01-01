# Liquid Glass development checks

These results describe component tests for the 1.4.3 development build. They do not establish recognition accuracy, battery use, sustained frame rate or stability on a physical Android phone.

| Check | Observed result |
| --- | --- |
| ARM64 APK | Passed Android v3 signature verification and 16 KiB ZIP alignment. Minimum API 29. |
| DEX | Resolved 300 distinct type, method and field references between rebuilt and retained extension classes, including inherited SDK methods. |
| English TinyASR via desktop JNI | 500 successful open, stream, finish and release cycles. Each returned a partial hypothesis and a final result containing “keyboard”. Tested five buffer sizes. 2,670 seconds of repeated synthetic speech processed in 750.9 seconds. |
| Continuous desktop session | One hour of PCM input in 188.3 seconds. A synthetic utterance followed by silence every minute produced 60 commits. |
| Language selection | All seven choices initialized and emitted no words on the silence fixture. The unsupported code was rejected. Only English was tested with speech. |
| Text and meter | 1,000 transcript sequences, 10,000 spectral frames, silence decay and field exclusions passed. |
| Android graphics | Two Robolectric API 37 native graphics tests passed. The lens compiled, software drawing covered four appearances and 4,000 press states, and 1,000 layout requests preserved the key background instance. The fixture retained its geometry, listener, padding and original style on restoration. |
| Orb | 1,000 timed scene changes and 10,000 synthetic swipes passed. Pinch, vertical drag, cancellation and voice decay were checked. The local HTML also rendered in Chromium WebGL. |

## Remaining device checks

Test the signed APK on a spare ARM64 device before relying on it. Use the test editor described in [the guide](README.md) with a normal and a password field. Test recording, interruptions, backgrounding, input switching, WebView initialization, low-memory fallback and sustained typing. Verify touch targets, text contrast and the AGSL lens on an Android 13+ GPU. Measure heat and frame timing on representative devices. The desktop recognition and graphics suites cannot substitute for these checks.
