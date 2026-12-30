package io.github.steffenbb.lanterntv.tv.extras

import android.content.Intent
import android.net.Uri
import android.service.dreams.DreamService
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.steffenbb.lanterntv.tv.calm.rememberLanternMotionPolicy

/**
 * Lantern as Android's screensaver: [LanternScreensaver] over the
 * profile's unseen, well-matched titles. OK opens the title in the app
 * (`silo://lantern/title/<id>`), any other key wakes the TV as usual.
 * Respects Calm mode (crossfades only).
 */
class LanternDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@LanternDreamService)
            setViewTreeSavedStateRegistryOwner(this@LanternDreamService)
            setContent {
                val calm = rememberLanternMotionPolicy().calm
                LanternScreensaver(
                    calm = calm,
                    onOpen = { card -> open(card.id) },
                    onExit = { finish() },
                )
            }
        }
        window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        setContentView(view)
        registry.currentState = Lifecycle.State.STARTED
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDreamingStopped() {
        registry.currentState = Lifecycle.State.STARTED
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDetachedFromWindow()
    }

    private fun open(contentId: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(titleLink(contentId)))
            .setPackage(packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
        finish()
    }

    companion object {
        /** The app's own link to a Lantern title page (handled by the TV app's deep links). */
        fun titleLink(contentId: String): String = "silo://lantern/title/" + Uri.encode(contentId)
    }
}
