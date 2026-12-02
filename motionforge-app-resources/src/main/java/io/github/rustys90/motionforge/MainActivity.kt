package io.github.rustys90.motionforge

import android.net.Uri
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import io.github.rustys90.motionforge.media.MediaFiles
import io.github.rustys90.motionforge.state.EditorState
import io.github.rustys90.motionforge.ui.EditorScreen


@Composable
private fun NexCutEditorSwitcher(onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
        Box(Modifier.padding(top = 8.dp, end = 8.dp)) {
            IconButton(onClick = { expanded = true }) {
                Text("NexCut ▾")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                listOf(
                    "video" to "NexCut Video",
                    "audio" to "NexCut Audio",
                    "draw" to "NexCut Motion — рисование",
                    "motion" to "NexCut Motion — анимация",
                    "graphics" to "NexCut Graphics",
                    "all" to "Все редакторы",
                ).forEach { (id, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            expanded = false
                            onSelect(id)
                        },
                    )
                }
            }
        }
    }
}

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

    @Suppress("DEPRECATION")
    private fun importSharedMedia(source: Intent?) {
        if (source == null) return
        val uris = linkedSetOf<Uri>()
        when (source.action) {
            Intent.ACTION_SEND -> {
                val stream = if (Build.VERSION.SDK_INT >= 33) {
                    source.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    source.getParcelableExtra<android.os.Parcelable>(Intent.EXTRA_STREAM) as? Uri
                }
                stream?.let(uris::add)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streams = if (Build.VERSION.SDK_INT >= 33) {
                    source.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    source.getParcelableArrayListExtra<android.os.Parcelable>(Intent.EXTRA_STREAM)
                        .orEmpty().filterIsInstance<Uri>()
                }
                uris.addAll(streams)
            }
            Intent.ACTION_VIEW -> source.data?.let(uris::add)
            else -> return
        }
        source.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(uris::add)
        }
        uris.forEach { uri ->
            val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
                ?: source.type.orEmpty()
            val isVideo = mime.startsWith("video/")
            if (isVideo || mime.startsWith("image/")) {
                runCatching { editor.addMedia(uri, isVideo = isVideo) }
            }
        }
    }

    private fun switchEditor(editorId: String) {
        when (editorId) {
            "video" -> startActivity(Intent().setClassName(packageName, "io.github.artcraftandroid.capcraft.NexCutCapCraftActivity"))
            "audio" -> startActivity(Intent().setClassName(packageName, "com.typezero.resound.NexCutResoundActivity"))
            "draw" -> startActivity(Intent(this, android.app.NativeActivity::class.java))
            "motion" -> startActivity(Intent().setClassName(packageName, "com.donnclab.kinetiframe.MainActivity"))
            "graphics" -> Unit
            "all" -> startActivity(Intent().setClassName(packageName, "app.absentmotion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        importSharedMedia(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val media = MediaFiles(this)
        editor = EditorState(this, media)
        importSharedMedia(intent)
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
                        NexCutEditorSwitcher(onSelect = ::switchEditor)
                    }
                }
            }
        }
    }
}
