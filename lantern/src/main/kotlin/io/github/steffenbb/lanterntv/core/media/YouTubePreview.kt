package io.github.steffenbb.lanterntv.core.media

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.WeakHashMap

/**
 * A muted, looping YouTube trailer in YouTube's own embedded player (the
 * IFrame Player API in the system WebView): streamed by YouTube, nothing
 * downloaded or stored. Invisible until the video actually plays, then
 * fading in; gone again if YouTube refuses it (embedding off, autoplay
 * blocked, an error). Never takes focus or touches, so the D-pad and taps
 * stay with the page. [over] is drawn over the video (a scrim) and fades
 * with it.
 *
 * Every preview on a screen shares one WebView ([YouTubePreviewPool]): a
 * new title switches the video (`loadVideoById`) instead of building a
 * player, the player is paused when the screen pauses and released when it
 * stops.
 */
@Composable
fun YouTubePreview(
    key: String,
    modifier: Modifier = Modifier,
    fade: Boolean = true,
    /** With sound: it fades in once the video plays ("Lyd på trailere"). */
    sound: Boolean = false,
    /** The volume the sound fades in to (YouTube's 0–100). */
    volume: Int = TrailerPreviews.SOUND_VOLUME,
    over: @Composable () -> Unit = {},
) {
    if (LocalInspectionMode.current || !TrailerPreviews.isYouTubeKey(key)) return
    var playing by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    if (failed) return
    val alpha by animateFloatAsState(
        if (playing) 1f else 0f,
        if (fade) tween(TrailerPreviews.FADE_IN_MS) else snap(),
        label = "youtubePreview",
    )
    val pool = rememberYouTubePreviewPool() ?: return
    Box(modifier.focusProperties { canFocus = false }.alpha(alpha)) {
        androidx.compose.runtime.key(key) {
            AndroidView(
                factory = { context ->
                    FrameLayout(context).also { container ->
                        pool.attach(
                            YouTubePreviewPool.Attachment(
                                container = container,
                                key = key,
                                sound = sound,
                                volume = volume,
                                onState = { state -> if (state == TrailerPreviews.STATE_PLAYING) playing = true },
                                onError = { failed = true },
                            ),
                        )
                    }
                },
                onRelease = { container -> pool.detach(container) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        over()
    }
}

/**
 * Builds the screen's pooled player while the app is idle (a title with a
 * preview has focus, the preview is still 1.5 s away), so the first video
 * starts without waiting for the WebView and YouTube's script.
 */
@Composable
fun YouTubePreviewWarmUp() {
    if (LocalInspectionMode.current) return
    val pool = rememberYouTubePreviewPool() ?: return
    DisposableEffect(pool) {
        val queue = Looper.myQueue()
        val idle = android.os.MessageQueue.IdleHandler {
            pool.warm()
            false
        }
        queue.addIdleHandler(idle)
        onDispose { queue.removeIdleHandler(idle) }
    }
}

@Composable
private fun rememberYouTubePreviewPool(): YouTubePreviewPool? {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    return remember(owner, context) { YouTubePreviewPool.of(owner, context) }
}

/**
 * One YouTube player for one screen (a [LifecycleOwner]: a navigation
 * destination or an activity). Holds at most one WebView, shown in whichever
 * preview is attached; paused with the screen (ON_PAUSE), released when the
 * screen stops (ON_STOP) and built again when it starts while a preview
 * still wants it.
 */
internal class YouTubePreviewPool private constructor(private val context: Context) : LifecycleEventObserver {
    class Attachment(val container: FrameLayout, val key: String, val sound: Boolean, val volume: Int, val onState: (Int) -> Unit, val onError: () -> Unit)

    private var web: PooledWebView? = null
    private var attachment: Attachment? = null
    private var stopped = false

    /** Builds the WebView and loads YouTube's player page (no video yet). */
    fun warm() {
        if (web == null && !stopped) web = create()
    }

    fun attach(next: Attachment) {
        attachment = next
        if (stopped) return
        val view = web ?: create().also { web = it }
        (view.parent as? ViewGroup)?.takeIf { it !== next.container }?.removeView(view)
        if (view.parent == null) {
            next.container.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        view.load(next.key, next.sound, next.volume)
    }

    fun detach(container: FrameLayout) {
        if (attachment?.container !== container) return
        attachment = null
        web?.let { view ->
            view.command("hygStop()")
            (view.parent as? ViewGroup)?.removeView(view)
        }
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        when (event) {
            Lifecycle.Event.ON_PAUSE -> web?.let {
                it.command("hygPause()")
                it.onPause()
            }
            Lifecycle.Event.ON_RESUME -> web?.let {
                it.onResume()
                if (attachment != null) it.command("hygPlay()")
            }
            Lifecycle.Event.ON_STOP -> {
                stopped = true
                release()
            }
            Lifecycle.Event.ON_START -> {
                stopped = false
                attachment?.let { attach(it) }
            }
            Lifecycle.Event.ON_DESTROY -> {
                release()
                attachment = null
                source.lifecycle.removeObserver(this)
                synchronized(pools) { pools.remove(source) }
            }
            else -> Unit
        }
    }

    private fun create(): PooledWebView = PooledWebView(context).also { view ->
        view.listen(
            onState = { state, key -> attachment?.takeIf { it.key == key }?.onState?.invoke(state) },
            onError = { key -> attachment?.takeIf { it.key == key }?.onError?.invoke() },
        )
        view.loadDataWithBaseURL("${TrailerPreviews.EMBED_ORIGIN}/", TrailerPreviews.pooledEmbedHtml(), "text/html", "utf-8", null)
    }

    private fun release() {
        web?.let { view ->
            view.markDestroyed()
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.removeJavascriptInterface(BRIDGE)
            view.destroy()
        }
        web = null
    }

    companion object {
        private val pools = WeakHashMap<LifecycleOwner, YouTubePreviewPool>()

        /** The pool of [owner]'s screen, made on first use; null once the screen is destroyed. */
        fun of(owner: LifecycleOwner, context: Context): YouTubePreviewPool? {
            if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) return null
            return synchronized(pools) {
                pools.getOrPut(owner) {
                    YouTubePreviewPool(context).also { pool ->
                        pool.stopped = !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                        owner.lifecycle.addObserver(pool)
                    }
                }
            }
        }
    }
}

private const val BRIDGE = "Hyg"

/** A WebView that never takes focus, keys or touches: a picture behind the page. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
private class PooledWebView(context: Context) : WebView(context) {
    private var pageReady = false
    private var destroyed = false
    private var pending: String? = null

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = false
        isLongClickable = false
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        settings.javaScriptEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.domStorageEnabled = true
        settings.setSupportZoom(false)
        webViewClient = object : WebViewClient() {
            // The page never leaves the embed (no links out of a preview).
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

            override fun onPageFinished(view: WebView, url: String?) {
                if (destroyed) return
                pageReady = true
                fit()
                pending?.let { evaluateJavascript(it, null) }
                pending = null
            }
        }
    }

    fun markDestroyed() {
        destroyed = true
        pageReady = false
        pending = null
    }

    /** Switches to video [key] (checked as a YouTube id before it goes into the script), [sound] fading in. */
    fun load(key: String, sound: Boolean, volume: Int) {
        if (destroyed || !TrailerPreviews.isYouTubeKey(key)) return
        command("hygLoad('$key',$sound,${volume.coerceIn(1, 100)})")
    }

    /** The page sizes the video to cover this view: tell it the view's size in CSS pixels. */
    private fun fit() {
        if (destroyed) return
        val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
        if (width > 0 && height > 0 && pageReady) {
            evaluateJavascript("hygFit(${width / density},${height / density})", null)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    /**
     * Runs one of the page's functions. Before the page has loaded, a video
     * to load waits for it (the page itself waits for YouTube's player); a
     * stop drops it; pause and play have nothing to act on yet.
     */
    fun command(script: String) {
        if (destroyed) return
        when {
            pageReady -> evaluateJavascript(script, null)
            script.startsWith("hygLoad") -> pending = script
            script.startsWith("hygStop") -> pending = null
        }
    }

    fun listen(onState: (Int, String) -> Unit, onError: (String) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun state(value: Int, key: String) {
                    main.post { onState(value, key) }
                }

                @JavascriptInterface
                fun error(@Suppress("UNUSED_PARAMETER") code: Int, key: String) {
                    main.post { onError(key) }
                }
            },
            BRIDGE,
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean = false
}
