# NexCut 2D studio entry point

The KinetiFrame Android source entry point is now compiled into the NexCut app source set. Its Application owns the animation repositories and ViewModel factory; its Activity is registered as a non-exported internal destination. The NexCut home header exposes a compact **2D** action that launches this studio.

KinetiFrame app resources and bundled starter assets are supplied by the internal `:kinetiframeAppResources` Android library. The separate KinetiFrame launcher/application module remains excluded, so NexCut keeps one launcher activity and one package install.

The CI compile check includes the host app's `compileFossDebugKotlin` task in addition to the animation modules. This verifies Kotlin/Gradle wiring; a full APK build and on-device interaction test are still required before calling the integration complete.
