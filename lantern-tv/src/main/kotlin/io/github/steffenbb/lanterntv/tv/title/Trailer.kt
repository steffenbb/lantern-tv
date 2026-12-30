package io.github.steffenbb.lanterntv.tv.title

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Opens a YouTube trailer: the YouTube app for Android TV when it is there,
 * else whatever opens the web link. Returns false when nothing could.
 */
fun openYouTubeTrailer(context: Context, key: String): Boolean {
    val attempts = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")).setPackage(YouTubeTv),
        Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$key")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")),
    )
    for (intent in attempts) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    return false
}

const val YouTubeTv = "com.google.android.youtube.tv"
