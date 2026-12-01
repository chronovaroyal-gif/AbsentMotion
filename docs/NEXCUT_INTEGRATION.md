# NexCut integration plan

## Goal

Ship one Android application and one APK named **NexCut**. The video editor and the 2D animation studio must be available from the same installed app. There must be only one launcher entry; the animation studio is an internal destination, not a second separately installed app.

## Source projects

- Video / motion-graphics base: [AbsentMotion](https://github.com/Comett1225/AbsentMotion), currently forked into this repository. Upstream licence: GPL-3.0-or-later as stated by its project files.
- Hand-drawn 2D animation feature: [Trazo](https://github.com/hazielcampos/trazo), pinned as a Git submodule. It is built from Rust/egui as an Android NativeActivity library and packaged inside the NexCut APK. Its licence is GPL-3.0-or-later.
- Rigged 2D animation feature: [KinetiFrame](https://github.com/DonnC/kinetiframe), branch `develop`. It remains a separate editor destination for skeleton/bone animation and inverse kinematics. Its licence is Apache-2.0.

Keep upstream projects and their attribution/notices intact. Do not copy source without preserving the applicable licence and third-party notices.

## Verified architecture

### AbsentMotion

- Android application module is the repository's `:app` project, mapped to `android/` in root `settings.gradle.kts`.
- Android application ID and namespace are currently `app.absentmotion`.
- Shared Kotlin/Compose and native C++ engine live under `shared/`.
- Android entry point is `android/src/main/kotlin/app/absentmotion/MainActivity.kt`.
- Main manifest is `android/src/main/AndroidManifest.xml`.
- The current main manifest declares Vulkan 1.1 as a required device feature. The `compat` manifest overrides that feature to optional; this needs a deliberate device/build decision before the first NexCut APK.

### KinetiFrame

- Android application module is `:app`; its application ID is `com.donnclab.kinetiframe`.
- Its production code is split across `:core`, `:engine`, `:data`, `:media`, `:actors`, `:studio`, `:presentation`, and `:designsystem`.
- Its entry point is `app/src/main/java/com/donnclab/kinetiframe/MainActivity.kt`.
- Its service container is owned by `KinetiFrameApplication`; the activity currently casts the process Application to that class.
- The presentation module contains the screens; the app module owns navigation and dependency wiring.
- KinetiFrame currently uses Android Gradle Plugin 9.5.1, Kotlin 2.4.21 and Compose BOM 2026.09.00. AbsentMotion uses a different Android build setup, so the two Gradle roots cannot simply be nested.

## Integration strategy

1. Keep this repository's AbsentMotion Android app as the single application and launcher.
2. Bring KinetiFrame's production modules and required app wiring into this Gradle build as internal feature/library modules. Do not include KinetiFrame's independent application module as a second installed app.
3. Refactor KinetiFrame's root navigation into an embeddable animation entry point (or an internal, non-exported Activity) and keep its ViewModel factory, preferences, repositories and lifecycle ownership intact.
4. Add a NexCut home destination for **Video editor** and **2D animation**. The hand-drawn editor (Trazo) and bone-animation editor (KinetiFrame) are separate destinations inside NexCut Motion. Trazo runs as an internal NativeActivity in a dedicated `:trazo` process because its upstream Android event loop terminates its process when the activity closes. The two editors keep their own project formats and storage until an explicit, tested interchange format is designed.
5. Reconcile Gradle plugin/dependency versions and Android manifest declarations deliberately. Do not blindly replace either project's build files.
6. Retain GPL-3.0-or-later notices and source availability for Trazo, Apache-2.0 notices for KinetiFrame and GPL-3.0 notices for AbsentMotion, plus all third-party notices.
7. Add a GitHub Actions build for the single merged APK, run unit/lint/build checks, then test installation and both editor entry points on Android.

## Current implementation status

- [x] Fork branch `nexcut-development` is the development target.
- [x] AbsentMotion source/build structure inspected.
- [x] KinetiFrame source, licence, module layout and app entry point inspected.
- [x] Import KinetiFrame modules and app wiring into this repository.
- [x] Add Trazo as a pinned source submodule, wire its internal NativeActivity destination, and add the ARM64 native-library build/package steps to CI.
- [ ] Run the Android CI build and verify that the merged NexCut APK contains Trazo's native library.
- [ ] Complete device validation of Trazo lifecycle, file access, audio permissions and export inside NexCut.
- [x] Keep KinetiFrame available as the separate bone-animation destination; [ ] complete device validation of its rigging studio.
- [ ] Add the unified NexCut launcher/home and branding.
- [ ] Build and test one APK through GitHub Actions.

No application source or upstream project has been deleted or overwritten by this planning commit.


## Unified NexCut Studio

- [x] Add [CapCraft for Android](https://github.com/artcraft-android/capcraft-android) as a pinned source submodule (AGPL-3.0-or-later).
- [x] Embed its Android UI, generated UniFFI bindings, Rust editing engine and native media libraries through the internal `:capcraftHost` library module.
- [x] Route NexCut Studio from the NexCut applications menu; video, photo and audio workflows are provided from the same studio home.
- [x] Keep NexCut's existing KinetiFrame Application lifecycle and start the CapCraft engine through an internal runtime adapter.
- [x] Apply a build-time branding overlay to the upstream home/settings screen; keep source and licence availability text, remove the upstream repository link from the app UI.
- [ ] Run the full GitHub Actions compile after the remaining editor integrations are complete; the CapCraft native build requires FFmpeg, sherpa-onnx, Rust and Android NDK 29.
- [ ] Validate imports, project persistence, voice-over, photo tools, export and lifecycle on an Android device.

CapCraft is distributed under AGPL-3.0-or-later. Its source, upstream notices and third-party licences are retained in the NexCut source tree and packaged licence assets. The NexCut APK has not been built or device-tested as part of this integration step.
