# Roadmap

Updated 2026-12-26. [Main](https://github.com/Azentrius/lautwerk/tree/main) is at **0.3.2**.
The **0.3.3** native voice experiment remains in [draft PR #52](https://github.com/Azentrius/lautwerk/pull/52).
The [changelog](CHANGELOG.md) covers version history.

## What has been tested

| Scope | Observed result | Limits |
| --- | --- | --- |
| [0.3.2 phone and car packages](docs/evidence/0.3.2/README.md) | 100 JVM tests, 23 phone tests and 18 car tests passed. The Pixel played fixed text and the phone voice previews were audible. | The car tests ran on the phone. No DHU or vehicle session was part of this run. |
| [0.3.3 system assistant on Pixel 6 Pro](docs/NATIVE_CONTROLS_EXPERIMENT.md#chatgpt-system-assistant-trial) | With ChatGPT as assistant, the pinned Claude shortcut opened Voice directly and the PC played the reply. Android rejected the first ChatGPT request 35 ms after reporting the window displayed. | One Claude run. The ChatGPT attempt preceded the visibility delay. |
| [0.3.3 conversations on Pixel 6 Pro](docs/evidence/native-controls-0.3.3/pixel-6-pro.md) | Claude started Voice directly. ChatGPT opened text chat on all four DHU attempts. DHU Hang up worked for Claude and for a manually started ChatGPT background conversation. Both replies came through the Pixel. | The ChatGPT shortcut also failed intermittently outside Lautwerk. The cause, input microphone, interruption during speech and vehicle routing remain open. |
| [0.3.3 controls on Pixel 10 Pro](docs/evidence/native-controls-0.3.3/README.md) | On Android 17, three Start / Hang up cycles per app passed from the DHU. The microphone stopped each time. | No question was asked. The device and app versions differed from the Pixel 6 Pro trial. |
| [Previous DHU audio tests](docs/CAR_VOICE.md) | Local microphone echo and a Claude Haiku 4.5 conversation worked through Lautwerk's API mode. | The older build used different package IDs. End-to-end API conversations on the current DHU build still need testing. |
| [Previous ID.7 trial](docs/SIDELOAD_TEST_REPORT.md) | The launcher showed the earlier prototype and opened it. | Vehicle audio and a repeatable installation path for the current packages remain open. |

## Next tests for the draft

Keep the native controls off by default. Run these checks with a stationary setup and explicit
consent for the temporary assistant role and notification access. Record app versions, the audio
route and observed results. Keep recordings, chat content and credentials out of the reports.
Follow the [setup and rollback guide](docs/NATIVE_CONTROLS_EXPERIMENT.md)
and restore the original settings after each test session.

1. **Retest ChatGPT via [system assistance](docs/NATIVE_CONTROLS_EXPERIMENT.md#chatgpt-system-assistant-trial).**
   Check the measured delay and whether the animation callback arrived for each attempt.
   Pin Claude while Lautwerk holds the role, enable the new option and switch the role to ChatGPT.
   Keep screen context and screenshots off. From the DHU, distinguish a missing phone window,
   an Android rejection and an accepted request. Count a direct start only if Voice opens without
   a phone tap and the app uses the microphone. Test first start and two manual restarts.
2. **Repeat the Claude trial.** With ChatGPT still selected, test the pinned Claude voice shortcut
   and Hang up. Record whether Android still grants shortcut access. After a Claude update
   reselect and pin again. If blocked, restore Lautwerk as assistant and verify the original
   Claude path. Compare ChatGPT's “Audio” shortcut on matched versions as a separate control.
3. **Verify audio and interruption.** Identify the active input microphone independently of
   the speaker. For each app, press Hang up during a spoken reply. Check audible playback and
   microphone release separately, then try another explicit Start without touching the phone.
   Record any manual Voice start separately from a successful DHU start.
4. **Check recovery.** Interrupt connectivity and restart the listener or app process.
   Check that old actions disappear, reconnecting never sends a duplicate request, and the
   user can explicitly start again. Verify that a locked phone blocks Start. Test Hang up
   after locking separately.
5. **Repeat in a parked ID.7.** After the DHU checks pass, verify launcher visibility,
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
