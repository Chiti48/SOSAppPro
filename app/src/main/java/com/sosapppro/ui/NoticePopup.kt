package com.sosapppro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sosapppro.ui.icons.PhosphorIcons

@Composable internal fun NoticePopup(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier.widthIn(max = 560.dp).fillMaxWidth().padding(12.dp)) { data ->
        Snackbar(
            modifier = Modifier.testTag("notice-popup"),
            shape = RoundedCornerShape(16.dp),
            dismissAction = {
                IconButton(onClick = data::dismiss, modifier = Modifier.testTag("notice-dismiss")) {
                    Icon(PhosphorIcons.X, "ปิดข้อความแจ้งเตือน")
                }
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(PhosphorIcons.Info, null, Modifier.size(20.dp))
                Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
