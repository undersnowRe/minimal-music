package com.maxrave.simpmusic.expect

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.simpmusic.web.OfficialMusicActivity
import org.koin.mp.KoinPlatform.getKoin
import java.util.Locale

actual fun openOfficialMusic(videoId: String, useApp: Boolean): Boolean {
    if (!Regex("[A-Za-z0-9_-]{11}").matches(videoId)) return false
    val context = getKoin().getOrNull<AppCompatActivity>() ?: return false
    if (context.isFinishing || context.isDestroyed) return false
    // Only hand off the public track ID. Each destination uses its own sign-in.
    val intent =
        if (useApp) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?v=$videoId"))
                .setPackage("com.google.android.apps.youtube.music")
        } else {
            Intent(context, OfficialMusicActivity::class.java).putExtra(OfficialMusicActivity.EXTRA_VIDEO_ID, videoId)
        }
    try {
        context.startActivity(intent)
    } catch (_: RuntimeException) {
        val japanese = Locale.getDefault().language == "ja"
        val message =
            if (useApp) {
                if (japanese) "公式アプリを開けません。Webモードをお試しください。" else "Could not open YouTube Music. Try Web mode."
            } else {
                if (japanese) "Webモードを開けませんでした。" else "Could not open YouTube Music Web mode."
            }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        return false
    }
    // A missing/disabled app must not interrupt native playback.
    getKoin().getOrNull<MediaPlayerHandler>()?.player?.pause()
    return true
}
