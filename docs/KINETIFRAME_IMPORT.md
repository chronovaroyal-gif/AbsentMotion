# KinetiFrame source integration

KinetiFrame is pinned as a Git submodule at `third_party/KinetiFrame` (upstream commit `397376bbcb2431b4493fd7748c3f4f9cf65103eb`, branch `develop`). The upstream application is not included as a second Gradle app.

The NexCut Gradle build now includes the eight production modules as subprojects:

- `:core`
- `:engine`
- `:data`
- `:media`
- `:actors`
- `:studio`
- `:presentation`
- `:designsystem`

The NexCut Android app depends on these modules. Their Android/JVM convention plugins and dependency catalog are hosted in the NexCut root build so the imported modules use the same Gradle build and produce classes/resources for the one NexCut APK.

The KinetiFrame application entry point, app-level resource bundle, and navigation are the next integration layer. The current submodule import is source/build integration; it does not yet expose the 2D studio from the NexCut home screen. That UI launch is intentionally not claimed complete until its application lifecycle, resources, and manifest are wired and compiled.

The existing native submodules (Whisper.cpp, ncnn, FFamp) remain configured alongside KinetiFrame. All source changes are on `nexcut-development`.
