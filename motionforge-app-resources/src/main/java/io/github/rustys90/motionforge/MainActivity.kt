package io.github.rustys90.motionforge

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.rustys90.motionforge.media.MediaFiles
import io.github.rustys90.motionforge.state.EditorState
import io.github.rustys90.motionforge.ui.EditorScreen

class MainActivity : ComponentActivity() {

    lateinit var editor: EditorState
        private set

    private var pendingImagePicker = false

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        if (pendingImagePicker) {
            if (editor.addMedia(uri, isVideo = false)) {
                /* state toast handled internally */
            }
            pendingImagePicker = false
        } else {
            editor.addMedia(uri, isVideo = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val media = MediaFiles(this)
        editor = EditorState(this, media)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val snackbar = remember { SnackbarHostState() }
                val toastMsg = editor.statusMessage
                val toastRev = editor.toastRevision
                LaunchedEffect(toastRev) {
                    toastMsg?.let { snackbar.showSnackbar(it) }
                }
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbar) }
                ) { inner ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color(0xFF14121A))
                            .padding(inner)
                    ) {
                        EditorScreen(
                            editor = editor,
                            onPickImage = {
                                pendingImagePicker = true
                                pickImage.launch("image/*")
                            },
                            onPickVideo = {
                                pendingImagePicker = false
                                pickImage.launch("video/*")
                            },
                            onClose = { finish() }
                        )
                    }
                }
            }
        }
    }
}
