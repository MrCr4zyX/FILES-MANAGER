package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.model.FileItem
import java.io.File

/** WebM plays through ExoPlayer, which handles VP8/VP9 WebM more reliably than VideoView. */
@Composable
fun WebmPlayerScreen(item: FileItem, onDismiss: () -> Unit, onOpenExternal: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    var error by remember(item.path) { mutableStateOf<String?>(null) }
    val player = remember(item.path) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true
            )
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(item.path))))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "Máy không phát được tệp này (${e.errorCodeName}). Hãy thử mở bằng app ngoài."
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player; keepScreenOn = true } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Đóng", tint = Color.White) }
            Text(item.name, Modifier.weight(1f), color = Color.White, maxLines = 1)
            IconButton(onClick = onShare) { Icon(Icons.Filled.Share, "Chia sẻ", tint = Color.White) }
            IconButton(onClick = onOpenExternal) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Mở bằng app ngoài", tint = Color.White)
            }
        }
        error?.let { Text(it, Modifier.align(Alignment.Center).padding(24.dp), color = Color.White) }
    }
}
