package com.example.nextgen

import android.os.Bundle
import android.content.Intent
import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.util.FileIntents
import com.example.ui.theme.TepSachTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Optional independent viewer; legacy gallery remains available for editing and playlists. */
class ImageViewerActivity : ComponentActivity() {
    companion object {
        fun open(context: Context, path: String) {
            context.startActivity(Intent(context, ImageViewerActivity::class.java).putExtra("path", path))
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: run { finish(); return }
        val file = File(path)
        setContent { TepSachTheme {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var busy by remember { mutableStateOf(false) }
            var scale by remember { mutableStateOf(1f) }
            var x by remember { mutableStateOf(0f) }
            var y by remember { mutableStateOf(0f) }
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
                Text(file.name, maxLines = 1)
                Row {
                    TextButton(onClick = { finish() }) { Text("Quay lại") }
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) { FileIntents.prepareSharePayload(context, listOf(file)) }
                                result.fold({ FileIntents.launchPreparedShare(context, it).getOrThrow() }, { throw it })
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: Exception) { Toast.makeText(context, e.message ?: "Không thể chia sẻ", Toast.LENGTH_SHORT).show() }
                            finally { busy = false }
                        }
                    }) { Text("Chia sẻ gốc") }
                    TextButton(onClick = { scale = 1f; x = 0f; y = 0f }) { Text("Đặt lại") }
                }
                AsyncImage(model = ImageRequest.Builder(context).data(file).build(), contentDescription = file.name,
                    contentScale = ContentScale.Fit, modifier = Modifier.weight(1f).fillMaxWidth()
                        .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            if (scale == 1f) { x = 0f; y = 0f } else {
                                x = (x + pan.x).coerceIn(-size.width * scale, size.width * scale)
                                y = (y + pan.y).coerceIn(-size.height * scale, size.height * scale)
                            }
                        } }.graphicsLayer(scaleX = scale, scaleY = scale, translationX = x, translationY = y))
            }
        } }
    }
}
