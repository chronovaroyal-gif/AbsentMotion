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


## Requested editor replacements (approved scope: three projects only)

The user selected exactly these replacements; do not add other new editor projects:

1. **NexCut RAW → CalibRaw** — source pinned at `third_party/CalibRaw`, upstream Android implementation is a Rust/wgpu NativeActivity. It requires its native Rust/CMake/NDK build, Vulkan-capable hardware and Android activity/native-library integration. Licence: GPL-3.0-or-later.
2. **NexCut Graphics → CropTop** — source pinned at `third_party/CropTop`. It is a multi-module Kotlin/Compose application with a C++/JNI editing engine, Hilt application setup, and its own build-logic. It must be adapted as an internal feature rather than installed as a second app; reconcile the Hilt application requirement with NexCut's existing KinetiFrame Application. Licence: GPL-3.0-or-later.
3. **NexCut Audio → Resound** — source pinned at `third_party/Resound`. It is a Kotlin/Compose multitrack audio editor with a manual `AppContainer`, FFmpeg dependency, recording, waveform editor and timeline. Expose its Compose root from an internal NexCut Activity or embedded navigation; do not keep a separate launcher. Licence: Apache-2.0.

Pinned upstream commits:
- CalibRaw: `3b7b15cd172ddea22cd545bbd9d58c187cc56f19`
- CropTop: `6352e7b28d5213857f0b2beccd32e99a36283c9d`
- Resound: `fdf6884c6c03adc3103e17c39fc39f87ba05a914`

Integration constraints:
- Replace the existing RAW and Graphics destinations; do not leave their old simple workspaces as the active editor.
- Resound becomes the dedicated Audio editor destination. CapCraft remains the unified video/photo/audio-capable studio; avoid duplicate menu entries and decide the handoff so Audio opens Resound.
- Do not add any other editor projects beyond these three.
- Preserve upstream source, GPL/Apache notices, third-party notices and source-offer obligations. Remove upstream names/links from user-facing branding only where legally permitted; never remove licence notices.
- These three source imports are the first source-integration stage only. The Android Gradle modules, internal Activities/Compose entry points, Hilt/Application reconciliation, Rust/C++ native builds, manifest merges, and single-APK verification remain pending. Do not mark the editors fully integrated or claim the APK is ready until CI and device tests pass.

### Follow-up progress (2026-12-01)

- [x] Resound: add the `:resoundHost` Android library module, include the pinned upstream Kotlin/Compose sources, and expose an internal `NexCutResoundActivity` with Editor, Multitrack and Library destinations.
- [x] Resound: connect the Audio destination from both compact/mobile and desktop NexCut home menus; remove a duplicate `onOpenAudioEditor` argument that would prevent Kotlin compilation.
- [x] Resound: include Compose preview dependencies required by the upstream source set.
- [ ] Resound: confirm Gradle dependency resolution, manifest merge, Kotlin compilation and native FFmpeg packaging. A Kotlin-only CI workflow has now been added; its first result is still pending.
- [ ] CalibRaw: convert the upstream Android app into an embeddable internal library/NativeActivity host and wire its Rust + CMake native build. The upstream Gradle script expects a Cargo workspace, `cargo metadata`, CMake-staged LibRaw/Lensfun/ONNX dependencies and a Rust `cargo xtask build-android` step; it cannot be integrated by adding a simple project dependency. Its Android build currently restricts the ABI to `arm64-v8a`, while NexCut also supports x86_64 builds.
- [ ] CropTop: include the core/feature modules, its included convention-plugin build, version catalog, Hilt graph and full native engine as an internal editor. The upstream app is not a library module; its `MainActivity` is a Hilt entry point and the editor route depends on multiple feature/core projects. Its native CMake build requires Vulkan shader tools (`glslc` and `spirv-val`) and pinned native codec/colour dependencies. Upstream minSdk is 31, which also conflicts with NexCut's API-26 compat variants unless those variants explicitly exclude CropTop or the product strategy changes.
- [ ] Replace the old RAW and Graphics launch destinations only after the new hosts compile and can open real media; do not temporarily point them at placeholder Activities.

A separate `.github/workflows/integration-compile.yml` workflow now runs on pushes and pull requests to `nexcut-development`. It compiles `:resoundHost:compileDebugKotlin` and `:app:compileFossDebugKotlin` only; it does not assemble or upload an APK. The workflow run has not yet been confirmed, so this is not evidence of a successful build.
The existing full APK workflow remains unchanged and is not triggered by ordinary branch pushes (it runs manually, on pull requests, or on `v*` tags).
