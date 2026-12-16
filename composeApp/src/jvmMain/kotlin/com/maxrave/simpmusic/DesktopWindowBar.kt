package com.maxrave.simpmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState

/** A compact Spotify-like window chrome that shares the app surface instead of a white native bar. */
@Composable
internal fun DesktopWindowBar(
    state: WindowState,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(36.dp).background(Color(0xFF121212)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).height(36.dp).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("SimpMusic", fontSize = 12.sp, color = Color.Gray)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            WindowChromeButton("—") { state.isMinimized = true }
            WindowChromeButton(if (state.placement == WindowPlacement.Maximized) "❐" else "□") {
                state.placement = if (state.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
            }
            WindowChromeButton("×", onClose)
        }
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun WindowChromeButton(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).clickable(onClick = onClick),
        fontSize = 14.sp,
        color = Color.Gray,
    )
}
