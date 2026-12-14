package com.maxrave.simpmusic.web

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale

/**
 * A separate foreground browser mode, not a stream extractor. Like YTMD, the official
 * site owns requests, session cookies, playback, audio/MV selection and its queue.
 * No JavaScript bridge, credentials export, UA impersonation, ad or entitlement overrides.
 */
class OfficialMusicActivity : Activity() {
    companion object {
        const val EXTRA_VIDEO_ID = "official_music_video_id"
        private const val HOME = "https://music.youtube.com/"
        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        private val ALLOWED_NAVIGATION = setOf(
            "music.youtube.com", "www.youtube.com", "youtube.com",
            "accounts.google.com", "consent.google.com", "consent.youtube.com",
        )
    }

    private lateinit var web: WebView
    private lateinit var status: TextView
    private val japanese get() = Locale.getDefault().language == "ja"
    private fun label(ja: String, en: String) = if (japanese) ja else en

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(18, 18, 18))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val toolbar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(title: String, action: () -> Unit) = Button(this).apply {
            text = title
            isAllCaps = false
            setOnClickListener { action() }
        }
        toolbar.addView(button(label("戻る", "Native app")) { finish() }, LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(button(label("ホーム", "Home")) { web.loadUrl(HOME) }, LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(button(label("再読み込み", "Reload")) { web.reload() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(toolbar, LinearLayout.LayoutParams(-1, -2))
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            text = label("公式Webモード · 再生はサイトの操作に従います", "Official web mode · use the site's player controls")
            setPadding(12, 8, 12, 8)
        }
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        val loadingBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        root.addView(loadingBar, LinearLayout.LayoutParams(-1, -2))
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val uri = request.url
                    val allowed = uri.scheme == "https" && uri.port in setOf(-1, 443) &&
                        uri.userInfo == null && uri.host in ALLOWED_NAVIGATION
                    if (!allowed) status.text = label("公式サイト以外への移動をブロックしました", "Navigation outside the official site was blocked")
                    return !allowed
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        status.text = label("ページを開けません。通信を確認し再読み込みしてください。", "Could not load the page. Check the connection and reload.")
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    loadingBar.progress = newProgress
                    loadingBar.visibility = if (newProgress == 100) View.GONE else View.VISIBLE
                }
            }
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        val id = intent.getStringExtra(EXTRA_VIDEO_ID)?.takeIf { VIDEO_ID.matches(it) }
        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) {
            web.loadUrl(if (id == null) HOME else Uri.parse(HOME + "watch").buildUpon().appendQueryParameter("v", id).build().toString())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        web.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.onResume()
    }

    override fun onPause() {
        // This foreground mode does not attempt to bypass the site's background playback rules.
        if (::web.isInitialized) {
            web.evaluateJavascript("document.querySelectorAll('audio,video').forEach(e=>e.pause())", null)
            web.onPause()
        }
        CookieManager.getInstance().flush()
        super.onPause()
    }

    @Deprecated("Use the toolbar to exit on predictive-back devices")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else finish()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.stopLoading()
            web.destroy()
        }
        super.onDestroy()
    }
}
