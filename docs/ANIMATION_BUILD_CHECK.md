# NexCut animation build check

The first CI checkout exposed that the original `.gitmodules` file also carries the AbsentMotion native dependencies. Those entries have been restored, with FFamp pinned to its upstream HTTPS repository, and KinetiFrame added alongside them.

The animation-module CI now installs only the supported Android SDK package set before requesting API 37 and compiling the imported Kotlin modules.
