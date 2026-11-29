plugins { id("kinetiframe.android.library") }

android {
    namespace = "com.donnclab.kinetiframe"
    sourceSets {
        getByName("main") {
            res.srcDir("../third_party/KinetiFrame/app/src/main/res")
            assets.srcDir("../third_party/KinetiFrame/app/src/main/assets")
        }
    }
}
