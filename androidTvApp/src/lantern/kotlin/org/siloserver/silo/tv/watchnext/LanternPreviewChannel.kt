package org.siloserver.silo.tv.watchnext

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.util.Log
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind

/**
 * The "Lantern" channel on Android TV's home screen: the profile's "Til
 * dig" picks, each opening Lantern's title page. Best effort: a launcher
 * without channels (Google TV) or a refused write leaves it be.
 */
@SuppressLint("RestrictedApi")
object LanternPreviewChannel {
    private const val TAG = "LanternChannel"
    const val CHANNEL_ID = "lantern_for_you"

    fun publish(context: Context, cards: List<Card>) {
        if (cards.isEmpty()) return
        runCatching {
            val helper = PreviewChannelHelper(context)
            val description = context.getString(io.github.steffenbb.lanterntv.core.R.string.hyg_for_you)
            val channelId = helper.allChannels.firstOrNull { it.internalProviderId == CHANNEL_ID }?.id
                ?: create(context, helper, description) ?: return
            val existing = readExistingPrograms(context, channelId)
            val keepIds = HashSet<String>(cards.size)
            cards.forEachIndexed { i, card ->
                val spec = program(channelId, card, i) ?: return@forEachIndexed
                keepIds.add(card.id)
                val prev = existing[card.id]
                val weight = MAX_WEIGHT - i
                val poster = card.artwork.backdrop ?: card.artwork.poster
                if (prev == null) {
                    helper.publishPreviewProgram(spec)
                } else if (prev.weight != weight || prev.title != card.title || prev.posterUri != poster) {
                    helper.updatePreviewProgram(prev.id, spec)
                }
            }
            existing.forEach { (providerId, prev) ->
                if (providerId !in keepIds) {
                    context.contentResolver.delete(TvContractCompat.buildPreviewProgramUri(prev.id), null, null)
                }
            }
        }.onFailure { Log.w(TAG, "Preview channel not written: ${it::class.simpleName}") }
    }

    /** Removes the channel (profile switch, sign-out). */
    fun clear(context: Context) {
        runCatching {
            val helper = PreviewChannelHelper(context)
            helper.allChannels.filter { it.internalProviderId == CHANNEL_ID }.forEach { helper.deletePreviewChannel(it.id) }
        }
    }

    private fun create(context: Context, helper: PreviewChannelHelper, description: String): Long? {
        val channel = PreviewChannel.Builder()
            .setDisplayName("Lantern")
            .setDescription(description)
            .setAppLinkIntentUri(Uri.parse("silo://lantern/home"))
            .setInternalProviderId(CHANNEL_ID)
            .setLogo(logo(context) ?: return null)
            .build()
        val id = helper.publishChannel(channel)
        // The app's first channel is its default one: shown without asking.
        runCatching { TvContractCompat.requestChannelBrowsable(context, id) }
        return id
    }

    private data class ExistingProgram(val id: Long, val weight: Int, val title: String?, val posterUri: String?)

    private fun readExistingPrograms(context: Context, channelId: Long): Map<String, ExistingProgram> {
        val projection = arrayOf(
            TvContractCompat.PreviewPrograms._ID,
            TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            TvContractCompat.PreviewPrograms.COLUMN_WEIGHT,
            TvContractCompat.PreviewPrograms.COLUMN_TITLE,
            TvContractCompat.PreviewPrograms.COLUMN_POSTER_ART_URI,
        )
        val out = LinkedHashMap<String, ExistingProgram>()
        context.contentResolver.query(
            TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
            projection,
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val providerId = c.getString(1)
                val weight = c.getInt(2)
                val title = c.getString(3)
                val poster = c.getString(4)
                if (!providerId.isNullOrBlank()) {
                    out[providerId] = ExistingProgram(id, weight, title, poster)
                } else {
                    // Remove legacy rows missing an internal provider id so they don't duplicate.
                    context.contentResolver.delete(TvContractCompat.buildPreviewProgramUri(id), null, null)
                }
            }
        }
        return out
    }

    private fun program(channelId: Long, card: Card, weight: Int): PreviewProgram? {
        val art = card.artwork.backdrop ?: card.artwork.poster ?: return null
        val wide = art == card.artwork.backdrop
        return PreviewProgram.Builder()
            .setChannelId(channelId)
            .setType(if (card.kind == CardKind.MOVIE) TvContractCompat.PreviewPrograms.TYPE_MOVIE else TvContractCompat.PreviewPrograms.TYPE_TV_SERIES)
            .setTitle(card.title)
            .setDescription(card.callout ?: card.overview)
            .setPosterArtUri(Uri.parse(art))
            .setPosterArtAspectRatio(if (wide) TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9 else TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
            .setIntentUri(Uri.parse("silo://lantern/title/" + Uri.encode(card.id)))
            .setInternalProviderId(card.id)
            .setWeight(MAX_WEIGHT - weight)
            .build()
    }

    private const val MAX_WEIGHT = 1000

    private fun logo(context: Context): Bitmap? = runCatching {
        val drawable = context.packageManager.getApplicationIcon(context.packageName)
        val size = 160
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))
        }
    }.getOrNull()
}
