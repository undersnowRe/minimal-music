package com.maxrave.simpmusic.expect

import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.simpmusic.web.OfficialMusicActivity
import org.koin.mp.KoinPlatform.getKoin

actual fun openOfficialMusic(videoId: String): Boolean {
    if (!Regex("[A-Za-z0-9_-]{11}").matches(videoId)) return false
    val context = getKoin().get<AppCompatActivity>()
    return runCatching {
        // Stop native playback before handing control to the independent website.
        getKoin().get<MediaPlayerHandler>().player.pause()
        context.startActivity(Intent(context, OfficialMusicActivity::class.java).putExtra(OfficialMusicActivity.EXTRA_VIDEO_ID, videoId))
        true
    }.getOrElse {
        Toast.makeText(context, "Could not open YouTube Music web mode", Toast.LENGTH_SHORT).show()
        false
    }
}
