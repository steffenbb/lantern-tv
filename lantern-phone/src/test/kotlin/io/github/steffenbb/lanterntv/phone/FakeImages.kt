package io.github.steffenbb.lanterntv.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import kotlin.math.abs

/**
 * Paints stand-in artwork for fake:// links, so screenshots show the layout
 * with images in place: posters with their title, textless backdrops and
 * stills, transparent logos (light or dark), portraits.
 */
object FakeImages {
    val handler = AsyncImagePreviewHandler { request ->
        val url = request.data as? String
        (url?.let(::paint) ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)).asImage()
    }

    private val cache = HashMap<String, Bitmap>()

    fun paint(url: String): Bitmap? = cache.getOrPut(url) {
        val path = url.removePrefix("fake://")
        val kind = path.substringBefore('/')
        val slug = path.substringAfter('/').substringBefore('?')
        val dark = url.contains("dark=1")
        when (kind) {
            "poster" -> poster(slug)
            "backdrop" -> landscape(slug, 960, 540, variant = 0)
            "still" -> landscape(slug, 640, 360, variant = 1)
            "logo" -> logo(slug, dark)
            "person" -> portrait(slug)
            else -> return null
        }
    }

    private fun hue(slug: String, shift: Int = 0): Float = ((abs(slug.hashCode()) + shift * 47) % 360).toFloat()

    private fun hsv(h: Float, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf(h % 360f, s, v))

    private fun titleOf(slug: String): String = when (slug) {
        "borgen" -> "BORGEN"
        "forbrydelsen" -> "FORBRYDELSEN"
        "druk" -> "DRUK"
        "jagten" -> "JAGTEN"
        "flammen" -> "FLAMMEN & CITRONEN"
        "kongens" -> "KONGENS FALD"
        "oernen" -> "ØRNEN"
        "stoevet" -> "NÅR STØVET HAR LAGT SIG"
        "boelgen" -> "BØLGEN"
        "klovn" -> "KLOVN"
        "riget" -> "RIGET EXODUS"
        "ryttere" -> "RETFÆRDIGHEDENS RYTTERE"
        "nattevagten" -> "NATTEVAGTEN"
        "smaa" -> "SMÅ ULYKKER"
        "skammer" -> "SKAMMERENS DATTER"
        "ditte" -> "DITTE"
        "broen" -> "BROEN"
        "frisoer" -> "DEN SKALDEDE FRISØR"
        "laerkevej" -> "LÆRKEVEJ"
        "matador" -> "MATADOR"
        "pusher", "pusher-trilogien" -> "PUSHER"
        "pusher2" -> "PUSHER II"
        "pusher3" -> "PUSHER 3"
        "babette" -> "BABETTES GÆSTEBUD"
        "dronningen" -> "DRONNINGEN"
        "bastarden" -> "BASTARDEN"
        "vogter" -> "VOGTEREN"
        "hygge" -> "HYGGENS HEMMELIGHED"
        "jagten2" -> "JAGTEN"
        else -> slug.uppercase()
    }

    private fun scene(canvas: Canvas, slug: String, w: Int, h: Int, variant: Int) {
        val h1 = hue(slug)
        val h2 = hue(slug, 3)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w * 0.3f, h.toFloat(), hsv(h1, 0.55f, 0.55f), hsv(h2, 0.75f, 0.16f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        // A low sun or a lamp.
        val cx = w * (0.25f + (abs(slug.hashCode()) % 50) / 100f)
        val cy = h * (0.32f + variant * 0.08f)
        paint.shader = RadialGradient(cx, cy, w * 0.32f, hsv(h1 + 30f, 0.35f, 1f), android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, w * 0.32f, paint)
        // Layers of land.
        paint.shader = null
        for (layer in 0..2) {
            val path = Path()
            val base = h * (0.58f + layer * 0.13f)
            path.moveTo(0f, h.toFloat())
            path.lineTo(0f, base)
            val steps = 6
            for (i in 1..steps) {
                val x = w * i / steps.toFloat()
                val y = base - h * 0.08f * ((((slug.hashCode() shr (i + layer)) and 7) / 7f) - 0.3f)
                path.lineTo(x, y)
            }
            path.lineTo(w.toFloat(), h.toFloat())
            path.close()
            paint.color = hsv(h2 + layer * 12f, 0.5f, 0.28f - layer * 0.07f)
            canvas.drawPath(path, paint)
        }
        // A figure.
        paint.color = hsv(h2, 0.4f, 0.06f)
        val fx = w * (0.6f + variant * 0.1f)
        val fy = h * 0.62f
        canvas.drawCircle(fx, fy - h * 0.13f, h * 0.045f, paint)
        canvas.drawRoundRect(fx - h * 0.06f, fy - h * 0.085f, fx + h * 0.06f, fy + h * 0.16f, h * 0.04f, h * 0.04f, paint)
    }

    private fun poster(slug: String): Bitmap {
        val w = 300
        val h = 450
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        scene(canvas, slug, w, h, variant = 2)
        val title = titleOf(slug)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val words = title.split(" ")
        val lines = if (title.length > 11 && words.size > 1) {
            val half = (words.size + 1) / 2
            listOf(words.take(half).joinToString(" "), words.drop(half).joinToString(" "))
        } else {
            listOf(title)
        }
        var size = 56f
        text.textSize = size
        while (lines.maxOf { text.measureText(it) } > w * 0.86f && size > 16f) {
            size -= 2f
            text.textSize = size
        }
        lines.forEachIndexed { index, line -> canvas.drawText(line, w / 2f, h * 0.8f + index * size * 1.1f - (lines.size - 1) * size * 0.4f, text) }
        text.textSize = 14f
        text.typeface = Typeface.DEFAULT
        text.alpha = 200
        canvas.drawText("EN FILM AF LANTERN", w / 2f, h * 0.08f, text)
        return bitmap
    }

    private fun landscape(slug: String, w: Int, h: Int, variant: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        scene(Canvas(bitmap), slug, w, h, variant)
        return bitmap
    }

    private fun logo(slug: String, dark: Boolean): Bitmap {
        val w = 600
        val h = 200
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val title = titleOf(slug)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) android.graphics.Color.rgb(28, 22, 30) else android.graphics.Color.WHITE
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        var size = 130f
        text.textSize = size
        while (text.measureText(title) > w * 0.98f && size > 30f) {
            size -= 4f
            text.textSize = size
        }
        canvas.drawText(title, 4f, h * 0.5f + size * 0.36f, text)
        return bitmap
    }

    private fun portrait(slug: String): Bitmap {
        val s = 240
        val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val h1 = hue(slug)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, s.toFloat(), hsv(h1, 0.35f, 0.55f), hsv(h1 + 40f, 0.5f, 0.25f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, s.toFloat(), s.toFloat(), paint)
        paint.shader = null
        paint.color = hsv(25f + (abs(slug.hashCode()) % 15), 0.35f, 0.82f)
        canvas.drawCircle(s / 2f, s * 0.42f, s * 0.2f, paint)
        paint.color = hsv(h1 + 180f, 0.3f, 0.3f)
        canvas.drawRoundRect(s * 0.18f, s * 0.68f, s * 0.82f, s * 1.2f, s * 0.2f, s * 0.2f, paint)
        paint.color = hsv(h1 + 20f, 0.4f, 0.2f)
        canvas.drawArc(s * 0.29f, s * 0.2f, s * 0.71f, s * 0.5f, 180f, 180f, true, paint)
        return bitmap
    }
}
