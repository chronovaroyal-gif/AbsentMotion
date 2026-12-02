package com.typezero.resound

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.typezero.resound.di.AppContainer
import com.typezero.resound.feature.edit.EditScreen
import com.typezero.resound.feature.edit.EditorOpenRequest
import com.typezero.resound.feature.edit.consumeEditorOpenRequest
import com.typezero.resound.feature.library.LibraryScreen
import com.typezero.resound.feature.timeline.TimelineScreen
import com.typezero.resound.ui.theme.ResoundTheme

class NexCutResoundActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.typezero.resound.core.io.ScratchSweeper.sweepAtStartup(cacheDir)
        val container = AppContainer(applicationContext)
        setContent {
            ResoundTheme {
                NexCutAudioRoot(container, ::switchEditor)
            }
        }
    }

    private fun switchEditor(editor: String) {
        when (editor) {
            "video" -> startActivity(Intent().setClassName(packageName, "io.github.artcraftandroid.capcraft.NexCutCapCraftActivity"))
            "audio" -> Unit
            "draw" -> startActivity(Intent(this, android.app.NativeActivity::class.java))
            "motion" -> startActivity(Intent().setClassName(packageName, "com.donnclab.kinetiframe.MainActivity"))
            "graphics" -> startActivity(Intent().setClassName(packageName, "io.github.rustys90.motionforge.MainActivity"))
            "all" -> startActivity(Intent().setClassName(packageName, "app.absentmotion.MainActivity").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }
}


@Composable
private fun NexCutEditorSwitcher(onSelect: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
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

private enum class NexCutAudioDestination(val label: String) {
    Editor("Редактор"),
    Multitrack("Дорожки"),
    Library("Библиотека"),
}

@Composable
private fun NexCutAudioRoot(container: AppContainer, onSwitchEditor: (String) -> Unit) {
    var destinationName by rememberSaveable {
        mutableStateOf(NexCutAudioDestination.Editor.name)
    }
    val destination = NexCutAudioDestination.valueOf(destinationName)
    var editorRequestUri by rememberSaveable { mutableStateOf<String?>(null) }
    var editorRequestId by rememberSaveable { mutableLongStateOf(0L) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NexCutAudioDestination.entries.forEach { item ->
                    NavigationBarItem(
                        selected = destination == item,
                        onClick = { destinationName = item.name },
                        icon = { Text(when (item) {
                            NexCutAudioDestination.Editor -> "♫"
                            NexCutAudioDestination.Multitrack -> "≋"
                            NexCutAudioDestination.Library -> "▤"
                        }) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { contentPadding ->
        Box(modifier = Modifier.padding(contentPadding).fillMaxSize()) {
            when (destination) {
                NexCutAudioDestination.Editor -> EditScreen(
                    waveformExtractor = container.waveformExtractor,
                    ffmpeg = container.ffmpeg,
                    recorder = container.recordingController,
                    playerFactory = container.playerFactory,
                    initialUri = editorRequestUri?.let(Uri::parse),
                    initialUriRequestId = editorRequestId,
                    onInitialUriAccepted = { acceptedId ->
                        val pending = editorRequestUri?.let {
                            EditorOpenRequest(editorRequestId, it)
                        }
                        editorRequestUri = consumeEditorOpenRequest(pending, acceptedId)?.uri
                    },
                )
                NexCutAudioDestination.Multitrack -> TimelineScreen(
                    waveformExtractor = container.waveformExtractor,
                    ffmpeg = container.ffmpeg,
                    session = container.timelineSession,
                    onBack = { destinationName = NexCutAudioDestination.Editor.name },
                )
                NexCutAudioDestination.Library -> LibraryScreen(
                    onOpenInEditor = { uri ->
                        editorRequestId += 1
                        editorRequestUri = uri.toString()
                        destinationName = NexCutAudioDestination.Editor.name
                    },
                )
            }
            NexCutEditorSwitcher(onSelect = onSwitchEditor)
        }
    }
}
