package io.github.shreyasskdev.tiledeck.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.ContentScale
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import io.github.shreyasskdev.tiledeck.R
import kotlin.math.ceil

/** Empty space above Inter's capital letters, as a share of the text size. */
private const val TRIM_TOP = 0.18f

private const val DISPLAY_SIZE_DP = 19f

/**
 * Text in Inter, for the iOS-style widgets. Widgets can only name fonts installed on the phone, so
 * it is drawn to a white bitmap. Tinting it keeps it following light and dark mode.
 */
@Composable
internal fun InterText(
    text: String,
    sizePx: Float,
    color: ColorProvider,
    weight: Int = 400,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = Int.MAX_VALUE,
    maxWidth: Dp? = null,
    /** Make a line that doesn't fit smaller before cutting it off, not only a long word. */
    shrinkLine: Boolean = false,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val widthPx = maxWidth?.let { (it.value * density).toInt().coerceAtLeast(1) }

    val bitmap = remember(text, sizePx, weight, widthPx, maxLines) {
        val paint = interPaint(context, sizePx, weight)
        // A word that can't fit on a line would be split anywhere, so make it a little smaller.
        if (widthPx != null) {
            val words = if (shrinkLine) listOf(text) else text.split(' ')
            val smallest = sizePx * if (shrinkLine) 0.8f else 0.7f
            while (paint.textSize > smallest && words.any { ceil(paint.measureText(it)) >= widthPx }) {
                paint.textSize *= 0.97f
            }
        }
        val natural = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, minOf(natural, widthPx ?: natural))
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        // Wrapping can leave the lines narrower than the box; trim it so the text stays centred.
        val used = (0 until layout.lineCount).maxOf { ceil(layout.getLineWidth(it)).toInt() }.coerceIn(1, layout.width)
        // The font leaves room above capitals that the small widget tiles can't spare.
        val trim = (paint.textSize * TRIM_TOP).toInt()
        Bitmap.createBitmap(used, (layout.height - trim).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.translate(0f, -trim.toFloat())
                layout.draw(canvas)
            }
    }
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = text,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(color),
        modifier = modifier.size((bitmap.width / density).dp, (bitmap.height / density).dp),
    )
}

/** White paint in the phone's own font, for text the original widgets have to draw themselves. */
internal fun systemTextPaint(sizePx: Float, weight: Int): TextPaint =
    whitePaint(sizePx).apply { typeface = if (weight >= 700) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }

private fun whitePaint(sizePx: Float) = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
    color = android.graphics.Color.WHITE
    textSize = sizePx
}

private fun interPaint(context: Context, sizePx: Float, weight: Int): TextPaint = whitePaint(sizePx).apply {
    typeface = ResourcesCompat.getFont(context, R.font.inter)
    // The display cut keeps large numbers tight; small labels need the roomier text cut.
    val opsz = if (sizePx >= DISPLAY_SIZE_DP * context.resources.displayMetrics.density) 32 else 14
    fontVariationSettings = "'wght' ${weight.coerceIn(100, 700)}, 'opsz' $opsz"
}
