package io.github.shreyasskdev.tiledeck.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.FontRes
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
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontStyle
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.shreyasskdev.tiledeck.R
import io.github.shreyasskdev.tiledeck.ui.theme.AppFont
import io.github.shreyasskdev.tiledeck.ui.theme.appFont
import kotlin.math.ceil

private const val DISPLAY_SIZE_DP = 19f

private val NUMBER = Regex("[0-9.]+%?")

/**
 * Text in the chosen font.
 *
 * Google Sans Flex keeps the widgets' own look: system text with serif numbers. Widgets can only
 * name fonts installed on the phone, so Geist is drawn to a white bitmap instead. Tinting it keeps
 * it following light and dark mode.
 *
 * A bitmap can't wrap by itself: pass [maxWidth] where the text may not fit on one line. [lift]
 * raises a bitmap onto the baseline of larger text beside it.
 */
@Composable
internal fun WidgetText(
    text: String,
    style: TextStyle,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = Int.MAX_VALUE,
    maxWidth: Dp? = null,
    lift: Dp = 0.dp,
) {
    if (appFont == AppFont.GoogleSansFlex) {
        Text(text, modifier, style, maxLines)
        return
    }
    val resources = LocalContext.current.resources
    val sizePx = (style.fontSize?.value ?: 14f) * resources.displayMetrics.density * resources.configuration.fontScale
    BitmapText(
        text, sizePx, style.color, style.fontWeight?.value ?: 400, style.fontStyle == FontStyle.Italic,
        modifier, maxLines, maxWidth, lift, face = if (text.matches(NUMBER)) WidgetFace.GeistMono else WidgetFace.Geist,
    )
}

/** A font that widgets draw themselves. The trims are the empty space above capitals and below the baseline. */
internal enum class WidgetFace(@param:FontRes val resId: Int, val trimTop: Float, val trimBottom: Float) {
    Geist(R.font.geist, 0.23f, 0.04f),
    GeistMono(R.font.geist_mono, 0.23f, 0.04f),
    Inter(R.font.inter, 0.18f, 0f),
}

/** Text drawn to a white bitmap in [face]. */
@Composable
internal fun BitmapText(
    text: String,
    sizePx: Float,
    color: ColorProvider,
    weight: Int = 400,
    italic: Boolean = false,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = Int.MAX_VALUE,
    maxWidth: Dp? = null,
    lift: Dp = 0.dp,
    /** Make a line that doesn't fit smaller before cutting it off, not only a long word. */
    shrinkLine: Boolean = false,
    face: WidgetFace = WidgetFace.Inter,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val widthPx = maxWidth?.let { (it.value * density).toInt().coerceAtLeast(1) }

    val bitmap = remember(text, sizePx, weight, italic, widthPx, maxLines, face) {
        val paint = facePaint(context, sizePx, weight, italic, face)
        // A word that can't fit on a line would be split anywhere, so make it a little smaller.
        if (widthPx != null) {
            val words = if (shrinkLine) listOf(text) else text.split(' ')
            val smallest = sizePx * if (shrinkLine) 0.8f else 0.55f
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
        // Slanted letters lean out of their own width.
        val lean = if (italic) ceil(sizePx * 0.14f).toInt() else 0
        // The font leaves room above capitals that the small widget tiles can't spare.
        val trim = (paint.textSize * face.trimTop).toInt()
        val trimBottom = (paint.textSize * face.trimBottom).toInt()
        Bitmap.createBitmap(used + lean, (layout.height - trim - trimBottom).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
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
        modifier = modifier.padding(bottom = lift).size((bitmap.width / density).dp, (bitmap.height / density).dp + lift),
    )
}

/** White paint in the chosen font. */
internal fun widgetTextPaint(context: Context, sizePx: Float, weight: Int): TextPaint =
    if (appFont == AppFont.Geist) {
        facePaint(context, sizePx, weight, italic = false, WidgetFace.Geist)
    } else {
        whitePaint(sizePx).apply { typeface = if (weight >= 700) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    }

private fun whitePaint(sizePx: Float) = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
    color = android.graphics.Color.WHITE
    textSize = sizePx
}

private fun facePaint(context: Context, sizePx: Float, weight: Int, italic: Boolean, face: WidgetFace): TextPaint =
    whitePaint(sizePx).apply {
        val large = sizePx >= DISPLAY_SIZE_DP * context.resources.displayMetrics.density
        typeface = ResourcesCompat.getFont(context, face.resId)
        // Inter's display cut keeps large numbers tight; small labels need the roomier text cut.
        val opsz = if (face == WidgetFace.Inter) ", 'opsz' ${if (large) 32 else 14}" else ""
        fontVariationSettings = "'wght' ${weight.coerceIn(100, 700)}$opsz"
        letterSpacing = when (face) {
            WidgetFace.Geist -> if (large) -0.02f else 0f
            WidgetFace.GeistMono -> -0.05f
            WidgetFace.Inter -> 0f
        }
        // Neither font brings an italic, so slanting the upright saves a second font file.
        if (italic) textSkewX = -0.165f
    }
