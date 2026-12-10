package com.maxrave.simpmusic.ui.screen.player.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import com.maxrave.simpmusic.ui.icon.SimpIcons
import com.maxrave.simpmusic.ui.icon.Headphones
import com.maxrave.simpmusic.ui.icon.Movie
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.rendition_audio
import simpmusic.composeapp.generated.resources.rendition_mv

@Composable
internal fun MusicRenditionToggle(state: NowPlayingContentState, actions: NowPlayingContentActions, modifier: Modifier = Modifier) {
    val videoSelected = state.screenData.isVideo && state.shouldShowVideo
    val enabled = !state.mvSwitching && !state.castState.isRemote && state.videoId != null
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier.clip(shape).background(Color.Black.copy(alpha = 0.32f)).selectableGroup().padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (video in listOf(false, true)) {
            val selected = video == videoSelected
            val canSelect = enabled && (!video || state.mvAvailable)
            Box(
                modifier = Modifier.clip(shape)
                    .background(if (selected) Color.White.copy(alpha = 0.20f) else Color.Transparent)
                    .selectable(selected = selected, enabled = canSelect, role = Role.Tab) {
                        if (!selected) actions.onSelectRendition(video)
                    }.heightIn(min = 40.dp).widthIn(min = 60.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (video && (state.mvLoading || state.mvSwitching)) {
                    CircularProgressIndicator(Modifier.size(15.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    val tint = Color.White.copy(alpha = if (selected || canSelect) 1f else 0.40f)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(if (video) SimpIcons.Movie else SimpIcons.Headphones, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                        Text(stringResource(if (video) Res.string.rendition_mv else Res.string.rendition_audio),
                            fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}
