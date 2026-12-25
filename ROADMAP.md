# Roadmap

Updated 2026-12-25. [Main](https://github.com/Azentrius/lautwerk/tree/main) is at **0.3.2**.
The **0.3.3** native voice experiment remains in [draft PR #52](https://github.com/Azentrius/lautwerk/pull/52).
The [changelog](CHANGELOG.md) covers version history.

## What has been tested

| Scope | Observed result | Limits |
| --- | --- | --- |
| [0.3.2 phone and car packages](docs/evidence/0.3.2/README.md) | 100 JVM tests, 23 phone tests and 18 car tests passed. The Pixel played fixed text and the phone voice previews were audible. | The car tests ran on the phone. No DHU or vehicle session was part of this run. |
| [0.3.3 native controls](https://github.com/Azentrius/lautwerk/blob/0ab2a295aa5e87f24d844639768e8e14db3e83a7/docs/evidence/native-controls-0.3.3/README.md) | On an unlocked Pixel 10 Pro with Android 17, three Start / Hang up cycles per app passed from the DHU. The microphone stopped each time. | The trial covered the controls in ChatGPT and Claude. No question was asked. Microphone inactivity cannot confirm server-side session closure. |
| [Previous DHU audio tests](docs/CAR_VOICE.md) | Local microphone echo and a Claude Haiku 4.5 conversation worked through Lautwerk's API mode. | The older build used different package IDs. The native apps and OpenAI car conversations need their own tests. |
| [Previous ID.7 trial](docs/SIDELOAD_TEST_REPORT.md) | The launcher showed the earlier prototype and opened it. | Vehicle audio and a repeatable installation path for the current packages remain open. |

## Next tests for the draft

Keep the native controls off by default. Run these checks with a stationary setup and explicit
consent for the temporary assistant role and notification access. Record app versions, the audio
route and observed results. Keep recordings, chat content and credentials out of the reports.
Follow the [setup and rollback guide](https://github.com/Azentrius/lautwerk/blob/0ab2a295aa5e87f24d844639768e8e14db3e83a7/docs/NATIVE_CONTROLS_EXPERIMENT.md)
and restore the original settings after each test session.

1. **Ask and interrupt.** In the DHU, start ChatGPT and Claude separately. Ask each a short
   question, verify which microphone and speakers carry the conversation, and let one reply
   finish. During a second reply, press Hang up. Check that playback and recording stop and
   that a fresh Start works without touching the phone.
2. **Check recovery.** Interrupt connectivity and restart the listener or app process.
   Check that old actions disappear, reconnecting never sends a duplicate request, and the
   user can explicitly start again. Verify that a locked phone blocks Start. Test Hang up
   after locking separately.
3. **Repeat in a parked ID.7.** After the DHU checks pass, verify launcher visibility,
   wireless reconnect, audio input and output, interruption and restart. Record the results
   separately for each app and for Lautwerk's own API mode.

Before moving the draft forward, decide whether the assistant role, notification access and
unlocked-phone requirement are acceptable. Recheck shortcuts and Hang up actions after app
updates. The official apps handle MCP approvals. General distribution still requires a supported
Android Auto category and a reproducible installation and update path.

## Other work

- **API conversations.** Retest Claude and exercise OpenAI end to end on the current DHU build.
  Preserve local output and microphone diagnostics without AI requests. Test longer sessions
  and provider switches. Keep model migrations explicit.
- **Device coverage.** Calls, Bluetooth headsets and Kia/AAWireless remain deferred. Reproduce
  the four [mixed-locale emulator failures](docs/evidence/0.1.16/README.md) independently of
  successful Pixel runs. Test Android 17 behavior changes before raising the target SDK from 36.
- **History and backups.** Check [text export](docs/CHAT_EXPORT.md) with cloud destinations and
  picker rotation. Plan paging and size limits for [large archives](docs/LOCAL_STORAGE.md).
  Encrypted backup, import and device transfer need an explicit restore flow. Text exports
  cannot restore a chat.
- **Design.** Resolve the [open design questions](docs/DESIGN_SYSTEM.md#open-points-to-return-to-the-design-system-maintainer)
  and repeat the host display and rotary checks when car layouts change.
