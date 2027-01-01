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
            Text("Tăng tốc chuyển vào Thùng rác (thử nghiệm)", style = MaterialTheme.typography.titleSmall)
            Text("Ưu tiên vùng lưu trữ riêng của ứng dụng trên cùng bộ nhớ, chỉ khi di chuyển nguyên tử được hỗ trợ (Android 11+). Khi tắt, vẫn thấy và khôi phục được mục đã chuyển. Không thay đổi phương thức xóa.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = enabled && Build.VERSION.SDK_INT >= 30,
            enabled = Build.VERSION.SDK_INT >= 30,
            onCheckedChange = { enabled = it; VolumeTrashEngine.setEnabled(context, it) })
    }
}
