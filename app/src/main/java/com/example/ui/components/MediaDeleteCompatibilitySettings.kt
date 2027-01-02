package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.data.VolumeTrashEngine

/** The sole delete workflow remains Raw File API. This switch only changes the
 * destination of new recycle-bin items when atomic move can be verified. */
@Composable
internal fun VolumeTrashSettings() {
    val context = LocalContext.current.applicationContext
    var enabled by remember { mutableStateOf(VolumeTrashEngine.enabled(context)) }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Tăng tốc chuyển vào Thùng rác", style = MaterialTheme.typography.titleSmall)
            Text("Tự động ưu tiên di chuyển cùng bộ nhớ (Android 11+). Nếu không hỗ trợ, sao chép và xác minh. Có thể tắt nếu thiết bị gặp lỗi tương thích.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = enabled && Build.VERSION.SDK_INT >= 30,
            enabled = Build.VERSION.SDK_INT >= 30,
            onCheckedChange = { enabled = it; VolumeTrashEngine.setEnabled(context, it) })
    }
}
