# Lautwerk

Lautwerk is an experimental Android app for voice conversations with OpenAI and Claude.
Bring your own API keys. The phone recognizes speech, sends the text to the selected provider
and reads the reply aloud using Android text-to-speech. You can search encrypted chat history,
export individual chats as text and switch between German and English.

**Android Auto is a prototype for stationary testing.** Use the Desktop Head Unit (DHU) or
a parked vehicle. Lautwerk has no approved Android Auto category for general AI conversations
and is unavailable on Google Play.

## Current status

| Version | What you can try | Evidence |
| --- | --- | --- |
| **0.3.2 on `main`** | Phone conversations and the Android Auto API prototype. Both use the phone's speech service. The optional Pocket / Alba integration has been removed. | [0.3.2 test report](docs/evidence/0.3.2/README.md) |
| **0.3.3 in [draft PR #52](https://github.com/Azentrius/lautwerk/pull/52)** | Optional debug controls for starting and ending Voice in the official ChatGPT and Claude apps. Disabled by default. | [Pixel 6 Pro conversations](docs/evidence/native-controls-0.3.3/pixel-6-pro.md) · [Pixel 10 Pro controls](docs/evidence/native-controls-0.3.3/README.md) |

On the **Pixel 6 Pro** running Android 17, the results differed by app.

- **Claude** entered Voice directly from the DHU. Hang up worked from the car display.
- **ChatGPT** opened text chat on all four DHU starts. Starting Voice manually on the phone
  and returning to the home screen let the tester end the background conversation from the DHU.

The tester heard both replies through the phone speaker. The input microphone and vehicle audio
route remain unverified. In an earlier Pixel 10 Pro test, both apps completed three Start / Hang up
cycles each without a spoken question. These results depend on the tested setup.

See the [roadmap](ROADMAP.md) for the next tests, the [changelog](CHANGELOG.md) for past
changes and [gradle.properties](gradle.properties) for the version in your checkout.

## Installation and vehicle tests

- **Already on 0.3.x?** [Update in place](docs/SIDELOADING.md#updating-to-032) to preserve
  local keys, settings and chats.
- **Coming from an older package?** The package IDs changed to `com.azentrius.lautwerk` in
  0.3.0. [Export wanted chats before replacing the old apps](docs/SIDELOADING.md#installing-030).
  Keys and history cannot migrate across package IDs. Text exports cannot be imported.
- **Testing in a vehicle?** The [ID.7 launcher check](docs/SIDELOAD_TEST_REPORT.md) used an
  older package. The [Claude audio test](docs/CAR_VOICE.md) used the DHU. Vehicle audio with
  the current build remains unverified.

## Quick start on Windows

1. Open the project in Android Studio and choose **JDK 17** for Gradle.
2. Install **Android SDK Platform 37.1** and **Build Tools 36.0.0** in SDK Manager.
3. Build the phone assistant with `app:debug` or the DHU prototype with `prototype-app:dhuDebug`.
   Follow the [Windows build and DHU guide](docs/START_WINDOWS.md) for the commands.
4. For the DHU, choose a provider and model on the prototype's phone screen. Open **Audio and
   conversation setup**. Run **Output test**, then **Microphone and recognition test**.
   Neither check contacts an AI provider.
5. For **Conversation** mode, enter a key in the prototype. Start the conversation on the
   car display. The same action becomes **End** while active. The phone selection screen's
   original Start button only increments a UI counter. See [car audio setup](docs/CAR_VOICE.md).

## Three separate builds

| Module / variant | Package | Purpose |
|---|---|---|
| `prototype-app:dhuDebug` | `com.azentrius.lautwerk.prototype.dhu` | Experimental car service, audio diagnostics and conversation setup |
| `prototype-app:phoneDebug` | `com.azentrius.lautwerk.prototype.phone` | Comparison app without car registration |
| `app:debug` | `com.azentrius.lautwerk` | Phone assistant with providers, history and voice |

Each package has private storage. Within the DHU prototype, the phone and car screens
share the provider and model selection. Selecting a model does not verify account access.
The prototype has its own API keys, voice preference and chat history.

## Android Auto limitations

The `dhuDebug` variant declares `androidx.car.app.category.POI` solely to register the local
template experiment. Lautwerk offers no places or navigation features. The `dhuRelease`
variant is disabled. Android Auto can hide or reject the prototype even after installation.
Lautwerk validates the host using the signed entries in the AndroidX library.

The [historical sideloading trial](docs/SIDELOAD_TEST_REPORT.md) recorded Google Play as the
installer even though the app was installed locally. This misrepresented the installation
source. That observation applies only to the tested setup and provides no distribution approval.
See the [sideloading guide](docs/SIDELOADING.md) for the limits of local testing.

## Modules

| Module | Responsibility |
| --- | --- |
| `core` | Provider and model types, selection validation, chat and storage interfaces |
| `providers` | OpenAI and Claude adapters, HTTP transport and error mapping |
| `storage` | Encrypted chat archives and API keys |
| `settings` | Provider selection and remembered model per provider |
| `voice` | Shared conversation flow, cancellation, audio interfaces and provider switching |
| `speech-output` | Android voice preferences, language handling and speech rate |
| `app` | Compose phone UI, speech adapters and microphone foreground service |
| `car-ui` | Host validation, car templates, audio recording, local recognition and playback |
| `prototype-app` | Prototype phone setup, offline comparison variant and DHU service |

The [personal assistant design study](docs/PERSONAL_ASSISTANT_SPIKE.md) explains the limits
of handing off to another app. The [phone voice guide](docs/VOICE.md) covers Lautwerk's own
conversation flow. See [app identity](docs/APP_IDENTITY.md), [design notes](docs/DESIGN_SYSTEM.md)
and the [design snapshot](design/azentrius/README.md) for UI references.

## Experiments on this branch

The [launcher](docs/HANDOFF_EXPERIMENT.md) and [Android Assist](docs/ASSIST_EXPERIMENT.md)
trials explore opening an official app. The separate [native voice prototype](docs/NATIVE_CONTROLS_EXPERIMENT.md)
uses a selected voice shortcut and an active Hang up action. A further phone opt-in tests
ChatGPT via `Activity.showAssist()`. With Lautwerk still selected as the Android assistant,
pin Claude's voice shortcut **before** switching the role to ChatGPT. On the Pixel 6 Pro this
preserved direct Claude Voice in one DHU trial, with the reply audible on the PC. Android
rejected the first ChatGPT request because it considered the phone window invisible.
Lautwerk now waits for stable visibility before making a single request.

Start requires an unlocked phone. Read the [setup and rollback instructions](docs/NATIVE_CONTROLS_EXPERIMENT.md#chatgpt-system-assistant-trial)
before changing the assistant role or granting broad notification access. Restore the original
settings afterwards. Both build flags are off by default. The official apps handle MCP approvals.

## Phone speech voices

Lautwerk uses the phone's configured Android text-to-speech service. The assistant keeps its
voice picker, language-specific choices, speech rate and preview controls. Online voices reported
by that service still require the existing explicit selection confirmation. Android Auto uses an
installed local voice from the phone's default service. It does not share the assistant's choice.
No separate voice engine, model pack or voice download is required by Lautwerk.

## Build tools

Use **JDK 17** and the [Gradle wrapper](gradle/wrapper/gradle-wrapper.properties) (9.9.3).
The [build](build.gradle.kts) uses Android Gradle Plugin 9.5.3 and Kotlin 2.4.21.
All Android modules compile against **SDK 37.1** with Build Tools 36.0.0. Both apps still
target SDK 36. Moving to target SDK 37 requires separate Android 17 behavior tests.

The [phone app](app/build.gradle.kts) uses Compose BOM 2026.12.00 and Activity 1.12.0.
The [car UI](car-ui/build.gradle.kts) uses Car App Library 1.9.0-alpha03.

## CI, releases and the repository

[CI](.github/workflows/android.yml) checks the version, runs the core, provider and voice JVM
tests, runs Android lint and builds the debug and instrumentation APKs. Device, DHU and vehicle
tests run separately. CI needs no API keys and makes no live AI requests.

Both apps derive their version from [gradle.properties](gradle.properties).
The manual [release workflow](.github/workflows/release.yml) packages the source archive,
checksums, signed build provenance and [release notes](CHANGELOG.md). Build APKs locally.
Keep keys, `local.properties`, build output and diagnostic logs out of Git.
See [SECURITY.md](SECURITY.md) for reporting instructions.

## Official references (checked 2026-10-11)

- [Car App Library and categories](https://developer.android.com/training/cars/apps/library)
- [DHU: ADB tunnel and test mode](https://developer.android.com/training/cars/testing/dhu)
- [Test distribution and the limit of "Unknown sources"](https://developer.android.com/training/cars/testing)
- [AndroidX Car App release notes](https://developer.android.com/jetpack/androidx/releases/car-app)

## License

Apache-2.0, see [LICENSE](LICENSE). Fonts, icons and the app icon come with their own terms, see
[NOTICE](NOTICE).

Lautwerk is an independent project and is not affiliated with or endorsed by OpenAI, Anthropic or
Google. OpenAI, ChatGPT, Anthropic, Claude, Android, Android Auto and Google Play are trademarks of
their respective owners.

Made by [Azentrius](https://azentrius.com).
