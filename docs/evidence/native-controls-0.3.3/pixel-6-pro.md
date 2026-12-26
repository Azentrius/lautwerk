# Native voice conversations on Pixel 6 Pro

On 25–26 December 2026, the tester used the Android Auto Desktop Head Unit (DHU) while
stationary. **Claude entered Voice directly. ChatGPT opened text chat on all four DHU
attempts.** The tester heard both apps reply through the Pixel. The ChatGPT reply required
a manual start on the phone.

| Test | ChatGPT | Claude |
| --- | --- | --- |
| Start from Lautwerk in the DHU | 0 of 4 entered Voice. All four opened chat without new microphone access. | The tester saw Voice open directly and Android recorded microphone use. |
| Spoken reply | Audible through the Pixel after tapping the voice control in the app. | Audible through the Pixel after a direct start. |
| Hang up from the DHU | Worked after the tester started Voice manually and returned to the home screen. | Worked repeatedly. After two logged requests, checks confirmed that microphone use and the foreground service had stopped. |
| Hang up during a spoken reply | Immediate interruption unverified. | Immediate interruption unverified. |

## Setup and method

- Unlocked Pixel 6 Pro, Android 17, German UI. Lautwerk 0.3.3-prototype (303),
  [tested revision 145cdc0](https://github.com/Azentrius/lautwerk/commit/145cdc03c5999ec0034d1f5a39c3c3d486b21077),
  with both [native control flags](../../NATIVE_CONTROLS_EXPERIMENT.md) enabled.
- ChatGPT 1.2026.349 (2634921), shortcut “Audio”. Claude 1.261224.19, shortcut
  “Sprachmodus starten”. The tester granted the temporary assistant role and notification
  access. The earlier Pixel 10 Pro rollback record applies only to that earlier test.
- DHU 2.0, 800 × 480 touch display. Android Auto 17.9.664044-release for the first session,
  18.2.664664-release for the evening repeat on 26 December (Car API 8).

The tester reported what opened and where replies were audible. We checked Lautwerk's
request events against Android's per-app microphone activity and foreground service state.
The app's start and end events report requests. Microphone activity alone cannot identify
the physical input or establish whether a remote session ended. All times below are CET.
This report omits conversation content, audio, account identifiers and raw logs.

## ChatGPT

| DHU start | State before the request | Observed result |
| --- | --- | --- |
| 25 Dec 23:44:10 | First attempt in the connected simulator | Text chat, no new microphone use |
| 25 Dec 23:45:34 | ChatGPT already open | Text chat, no new microphone use |
| 26 Dec 20:40:00 | Removed from Recents, process and foreground service still running | Text chat, no new microphone use |
| 26 Dec 20:43:41 | Removed from Recents, process running, previous foreground service gone | Text chat, no new microphone use |

**Manual control.** The in-app wave button started Voice. Hang up was initially unavailable
in the DHU. In a separate attempt, the tester started Voice and returned to the home screen.
Background conversations were already enabled. The tester confirmed that DHU Hang up worked,
and by 23:51 the app had released the microphone and its foreground service had stopped.

**Phone comparison.** With the simulator disconnected, the Pixel launcher's “Audio” shortcut
and the widget's wave button also opened text chat. The tester found no “Start with Voice”
switch. After swiping the app out of Recents, one direct “Audio” launch at about 20:32:29
entered Voice and used the microphone for about five seconds. With the DHU connected, the
tester described direct phone starts as intermittent. These phone attempts are excluded
from the four DHU attempts.

At 20:33:02 a separate, package-scoped `ACTION_ASSIST` request via ADB produced no visible
change or new microphone use. Before the final DHU test, Android stopped ChatGPT once and
restarted its process about 140 ms later for a bound service. We could not verify a cold
start. Removing the task or ending the earlier foreground service did not
reliably restore Voice.

## Claude

The 23:54:50 DHU start opened Voice. Android recorded about 40 seconds of microphone use.
The tester reported ending this first conversation in the DHU. No separate end event was
captured for that first interval.

| Subsequent observation | Independent check |
| --- | --- |
| 25 Dec 23:58:01 Hang up request | Microphone access and foreground service were inactive at 23:58:03. |
| 26 Dec 00:00:56 Start, 00:06:13 Hang up | Android recorded about 5 min 16 s of microphone use. The microphone and foreground service were inactive at 00:06:39. |

These are observation times. Neither interval measures how quickly an audible reply stopped.

## Implications for the draft

The [Pixel 10 Pro trial](README.md) completed three control cycles per app without a spoken
question. Both the device and the native app versions changed. This comparison cannot
isolate a cause for the ChatGPT failures. The same symptom occurred outside Lautwerk.
Keep starts explicit and avoid automatic retries. A delayed request can still open the microphone.

The [roadmap](../../../ROADMAP.md) tracks repeatability, microphone selection, interruption,
recovery and a parked vehicle test. No vehicle was involved in this trial.
