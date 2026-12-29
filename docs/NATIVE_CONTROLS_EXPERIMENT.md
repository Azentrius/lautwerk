# Native voice control prototype

Version 0.3.3, draft PR #52. Based on the architecture spike in PR #51 and the
[public shortcut and action audit](evidence/control-access-2026-11-01/README.md).
This is an isolated, parked-only Android 17 experiment, not a supported Android Auto category,
shipping assistant, external session API or proof of hands-free operation while driving.

## Scope

Build with both `-PcarHandoffExperiment=true -PnativeControlsExperiment=true`. The existing experiment
entry then opens a two-app picker and a separate Start / Hang up page for the selected app. The normal
API car template, model selection, phone voice selection, keys and histories are unchanged. Without
these flags the existing launcher/assist experiment and the default single-action car template retain
their behavior. The new activities and services are debug-source-set only and disabled by default.
They do not exist in the release library. The DHU release variant remains disabled.

The temporary phone setup uses framework controls without new design tokens. Car pages use the same
host-drawn `MessageTemplate`, title, primary color request and parked-only action guard. There is no
new upstream design rule and no production UI redesign. B2/B3 stay unchanged.

```mermaid
flowchart LR
    A[Explicit parked Start] --> B[Existing Lautwerk audio release fence]
    B --> C[Validate selected published voice shortcut]
    C --> D[LauncherApps.startShortcut]
    D --> E[Original app owns Voice]
    B --> K[Opt-in ChatGPT window on unlocked phone]
    K --> L[Check active assistant and privacy settings]
    L --> M[One showAssist request]
    M --> E
    F[Explicit parked Hang up] --> G[Revalidate current action lease]
    G --> H[Original PendingIntent.send without extras]
    H --> E
    I[Separately approved assistant role] -.-> C
    J[Separately approved notification access] -.-> G
```

## Separate consent gates

Do not grant either permission just to install or run fixture tests. Ask the user before each type
of access. The setup page only opens normal Android settings after an explanatory confirmation;
it does not change a role, enable a listener, request microphone access or start a native app itself.

1. **Assistant role:** temporarily select the Lautwerk control experiment as the digital assistant.
   Android documents shortcut-host access for the current launcher or active voice interaction
   service. The prototype does not replace the home launcher. Its system assistant gesture ends
   immediately; it provides no hotword, recording or speech recognition. Assist data and screenshots
   are disabled in metadata and through the service API. The inert recognition companion satisfies
   required service metadata; it is not selected as a recognition engine. On Android 12 and newer,
   that metadata attribute no longer selects the recognizer. Capture and verify the actual recognizer
   anyway. Restore the previous assistant and context settings after the test.
2. **Notification access:** Android's system grant covers notifications broadly. App-side filtering
   cannot narrow that grant. This implementation filters exact official packages and the current
   profile before examining foreground-service flags and action metadata. It does not read
   notification titles, bodies, extras, conversation content, remote-input values or MCP prompts.
   Reading an action label is necessary to find the published Hang up control. Revoke access after
   the bounded test. Disconnect and loss of access clear all in-memory actions.

Neither gate was exercised by the earlier action-label inspection. Permission to inspect those labels
does not authorize persistent listener access or sending an action. The new prototype requires its
own explicit test approval, including invocation of the app-published Hang up action.

## ChatGPT system assistant trial

The [Pixel 6 Pro shortcut trial](evidence/native-controls-0.3.3/pixel-6-pro.md) opened chat
on all four DHU attempts. On the same Android 17 phone, a separate foreground test app
called `Activity.showAssist(Bundle())` with ChatGPT 1.2026.349 as the active voice service.
Android rejected the first request because the activity was not yet visible. After reopening
the app, the tester saw the interactive Voice overlay on three consecutive requests.
The tester then restored Lautwerk as assistant and the separate test app was removed.
This result covers the phone only. Android may block a window launched from a car service.

On 26 December 2026 the tester used the DHU with [561fe60](https://github.com/Azentrius/lautwerk/commit/561fe60413e59a76f6901c3488bf1b2b23dc4c1d)
on the Pixel 6 Pro. ChatGPT held the assistant role. Both context options were off.

- **Claude 1.261225.19** entered Voice directly from the pinned shortcut even though Lautwerk
  no longer held shortcut-host permission. The tester heard Claude answer through the PC.
  Microphone access had ended at the next check. This round did not establish the input
  source or confirm a DHU Hang up action.
- **ChatGPT 1.2026.349** did not use the microphone. Android reported the phone window
  displayed at 21:40:30.956 and rejected `showAssistFromActivity` as not visible at
  21:40:30.991, 35 ms later. This was the first integrated request, before the delay below.

1. Use the debug build below. End existing audio sessions and unlock the phone. Leave the
   home launcher unchanged. Start with **Lautwerk** as digital assistant. In phone setup choose
   **Pin Claude voice shortcut** → **Sprachmodus starten** → **Pin for Lautwerk**. The pin
   also selects this shortcut for the original Claude path. If no voice entry is available,
   record that separately. The ChatGPT test can proceed without a pin.
2. Choose **Use Android assistant for ChatGPT** and confirm the warning. Open the assistant
   settings and select **ChatGPT**. Disable screen context and screenshots. Return to setup
   and check both entries. The separate notification grant remains necessary for Hang up.
   The setup buttons never start a voice conversation. Leave the phone unlocked.
3. In the stationary DHU, open Lautwerk's assistant picker and press **ChatGPT** → **Start**
   once. Do not touch the phone. Check for the temporary window, Voice overlay and microphone
   activity separately. If Hang up is available, press it and verify that the microphone stops.
   Otherwise end Voice on the phone. Repeat twice, only after the previous session has ended.
4. Keep ChatGPT selected. Try **Claude** → **Start** and Hang up. Check whether Voice opens
   directly. A saved pin only indicates local eligibility. Android can still refuse the request.
   Record the app version and whether the setup check reported shortcut-host access.
5. To revert, select **Lautwerk** as assistant again. Remove the Claude pin in setup and switch
   ChatGPT back to its shortcut. The original Claude shortcut path can be tested with Lautwerk
   as assistant. Restore the pre-test role, context settings and notification access afterwards.

The opt-in is off initially. A parked press creates one process-local request after the audio
release check. After a rendered frame, the private phone window must stay focused, resumed,
attached and visibly laid out. On Android 10 and newer the activity must also be top-resumed.
Lautwerk samples visibility each frame and waits at least **600 ms**. If the enter animation
completion callback is absent, it waits **1,200 ms** instead. These experimental intervals
do not guarantee Android's internal visibility state. Losing visibility during the delay
cancels the request. Before calling Android, Lautwerk rechecks the unlocked state, active
ChatGPT voice service, both disabled context settings, listener and window. The diagnostic
`control.assistWindow` records elapsed milliseconds since activity creation and whether the
animation callback arrived. Compare it with `control.showAssist` and independently check
microphone use. Unreadable settings block the call. A request expires after six seconds and
cannot survive screen exit, activity recreation or process death. An accepted call does not
prove that Voice started. No fallback or automatic retry occurs. The phone window has no
conversation data and supplies an empty assist payload. The active assistant may use the
microphone immediately. Use only in a stationary supervised test.

Android documents continued use of pinned shortcuts by a launcher after losing host access.
This trial checks whether the same behavior is available to a **former assistant**. While
Lautwerk has access it preserves this host's other Claude pins, calls `pinShortcuts` and
checks the result. With ChatGPT active it uses only the confirmed ID for the same profile
via `startShortcut`. Android enforces ownership. No launch intent is cached. An update or
changed selection invalidates the saved match. With Claude 1.261225.19, select and pin again
even if the earlier trial worked on 1.261224.19.

## Start and end contracts

The phone setup queries manifest and dynamic shortcuts in the current user profile. The initial
manifest-only trial found no voice entry for the installed ChatGPT version, although shortcut access
was granted. The revised prototype offers only enabled entries whose label matches a voice action
already observed in the public Pixel launcher: **Audio** for ChatGPT and **Sprachmodus starten** for
Claude. It excludes entries marked as conversations or carrying a locus ID before examining labels.
Other entries are not displayed, saved or logged. This is a narrow compatibility rule, not a universal
guarantee that a publisher has classified every shortcut correctly; unknown labels fail closed. The
picker currently targets those observed labels on this German Pixel. Private experiment preferences
hold the selected public ID and package version, plus the opt-in flag and, if confirmed, the
Claude pin ID and package update time. No shortcut intent or extras are read. An app update
requires shortcut reselection.
No matching entry, lost role, locked phone or launch exception produces a fixed diagnostic message;
there is no private-intent or launcher fallback.

The existing audio release fence must acknowledge cleanup of this DHU package before dispatch.
Timeout, failure or leaving the screen cancels a pending dispatch. **Precondition:** independently
installed Lautwerk sessions and other audio conversations must already be ended. The prototype
cannot stop other packages' Lautwerk services. A 15-second start-request debounce prevents repeated
requests across page changes; expiry only permits a new explicit attempt and does not infer success
or failure. There is no automatic retry, including after reconnect or process restart.

End matching intentionally supports only the observed English/German action pairs: Hang up / Mute
and Auflegen / Stummschalten (or their Unmute counterparts). Exactly one end action in exactly one
matching foreground-service record per target must exist. Its PendingIntent creator must be the
same official package and current profile. Reply actions, null intents, unknown labels, ambiguous
records and authentication-required actions are rejected. The original app may change this UI
contract in a future update; a missing action remains unavailable instead of guessing.

Before an explicit End, re-query live records and validate the rendered lease against notification
replacement, removal, listener reconnect and action changes. Consume once before sending the original
PendingIntent with **no fill-in intent or extras**. Never persist or log the PendingIntent, notification
key or native content. A notification update does not rearm a consumed action; removal is required.
The remaining race between final validation and the app processing the action cannot be eliminated
across processes. Android may cancel an intent, reject a launch, or allow a request without the
desired native effect. Fixed results report requests, not successful native session transitions.

No Listening, Speaking, MCP-waiting or Stopped inference is made. A visible Hang up action is a control
availability signal, not proof of an active conversation. A disappearing notification is not proof
of a stopped microphone or remote session. Both apps may process microphone audio as soon as their
voice shortcut starts; a no-question test is not an offline or no-network test.

## Build, install and rollback

Use JDK 17 and the pinned SDK. Preserve the installed DHU APK and test APK first. Do not uninstall,
clear app data, spoof installer origin, or weaken host validation. Stop on a signature conflict.

```powershell
.\gradlew.bat -PcarHandoffExperiment=true -PnativeControlsExperiment=true :prototype-app:assembleDhuDebug :prototype-app:assembleDhuDebugAndroidTest :car-ui:lintDebug :prototype-app:lintDhuDebug :voice:test
adb install -r prototype-app/build/outputs/apk/dhu/debug/prototype-app-dhu-debug.apk
adb install -r -t prototype-app/build/outputs/apk/androidTest/dhu/debug/prototype-app-dhu-debug-androidTest.apk
adb shell am instrument -w -r -e class com.azentrius.lautwerk.prototype.NativeControlTest -e nativeControlsExpected true com.azentrius.lautwerk.prototype.dhu.test/androidx.test.runner.AndroidJUnitRunner
adb shell am start -n com.azentrius.lautwerk.prototype.dhu/com.azentrius.lautwerk.car.controls.NativeControlSetupActivity
```

The fixture tests use fake audio and native controls. They neither grant access nor query native
notifications. Capture current assistant, voice interaction/recognition components, assist context
settings, the prototype listener's grant state and general device settings before a consented trial.
Afterward end native sessions, revoke only the prototype's newly granted listener access, restore the
previous assistant and all changed context settings, then compare the settings snapshot. Keep other
listeners and the Pixel launcher unchanged. Reinstall the saved APKs with `adb install -r` if rolling
back; no user data reset is needed. Do not install a disabled build while it is the selected assistant
or while its listener is still authorized; restore those grants first.

## Acceptance and evidence

| Check | Required result |
| --- | --- |
| Default and release isolation | Default debug components disabled; release contains no native control services/classes |
| Wrong role for selected route or missing listener | Start blocked. End requires a live listener and current action |
| ChatGPT system assistant | Explicit opt-in, active ChatGPT service, both privacy checks and one visible phone window required |
| Claude pin after switching | Test separately. No guessed ID, retry or automatic role change on rejection |
| Audio release failure or late callback | No native start after timeout, failure or screen exit |
| Duplicate Start/End and stale End | No duplicate dispatch, no cross-app action |
| Real DHU Start, both apps | Native voice visibly starts on the phone without a phone tap |
| Real DHU End, both apps | Native voice exits and microphone operation stops, checked independently |
| Restart | New explicit Start and End succeed without overlap |
| Native app update or unknown action | Reselection/unavailable; no guessed fallback |
| Locked phone | Start requests unlock while parked; End remains governed by the original action and Android |
| Listener disconnect/process death | Leases cleared, no automatic action; explicitly retest after reconnection |
| Network loss | No automatic retry or success claim; native recovery and native End require manual testing |
| Cleanup | Previous assistant/context/recognizer and listener state restored |

The [Pixel 10 Pro control trial](evidence/native-controls-0.3.3/README.md) passed three DHU
Start / Hang up cycles per app without a spoken question. The tester restored the original
assistant and access settings after that trial.

In the [Pixel 6 Pro conversation test](evidence/native-controls-0.3.3/pixel-6-pro.md), Claude
started directly. ChatGPT opened text chat on all four DHU attempts. DHU Hang up worked for
Claude and for a manually started ChatGPT background conversation. Both replies came through
the Pixel. Direct ChatGPT start remains unreliable on this setup.

Keep the prototype limited to supervised stationary tests. Verify the input microphone,
interruption during a reply, recovery and parked vehicle routing separately. Locked starts
remain blocked. The temporary assistant role, broad notification access, dependence on published
labels and lack of MCP status remain constraints. Calls, headsets and MCP approval tests remain
deferred. See the [roadmap](../ROADMAP.md) for the next checks.

## Sources

- [Activity.showAssist](https://developer.android.com/reference/android/app/Activity#showAssist(android.os.Bundle))
- [Activity.onEnterAnimationComplete](https://developer.android.com/reference/android/app/Activity#onEnterAnimationComplete())
- [Activity.onTopResumedActivityChanged](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean))
- [LauncherApps.pinShortcuts](https://developer.android.com/reference/android/content/pm/LauncherApps#pinShortcuts(java.lang.String,java.util.List,android.os.UserHandle))
- [LauncherApps shortcut access and start](https://developer.android.com/reference/android/content/pm/LauncherApps#hasShortcutHostPermission())
- [VoiceInteractionService](https://developer.android.com/reference/android/service/voice/VoiceInteractionService)
- [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
- [Notification.Action.actionIntent](https://developer.android.com/reference/android/app/Notification.Action#actionIntent)
- [Voice interaction metadata](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/res/values/attrs.xml)
