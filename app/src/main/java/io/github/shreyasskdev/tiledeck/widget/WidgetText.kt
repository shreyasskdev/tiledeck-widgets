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
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontStyle
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.shreyasskdev.tiledeck.ui.theme.AppFont
import io.github.shreyasskdev.tiledeck.ui.theme.appFont
import kotlin.math.ceil

/** Empty space above capital letters, as a share of the text size. */
private const val TRIM_TOP = 0.18f

private const val DISPLAY_SIZE_DP = 19f

/**
 * Text in the chosen font.
 *
 * Google Sans Flex keeps the widgets' own look: system text with serif numbers. Widgets can only
 * name fonts installed on the phone, so Inter is drawn to a white bitmap instead. Tinting it keeps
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
    if (appFont != AppFont.Inter) {
        Text(text, modifier, style, maxLines)
        return
    }
    val resources = LocalContext.current.resources
    val sizePx = (style.fontSize?.value ?: 14f) * resources.displayMetrics.density * resources.configuration.fontScale
    InterText(text, sizePx, style.color, style.fontWeight?.value ?: 400, style.fontStyle == FontStyle.Italic, modifier, maxLines, maxWidth, lift)
}

/** Text in Inter, whichever font is chosen. */
@Composable
internal fun InterText(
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
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val widthPx = maxWidth?.let { (it.value * density).toInt().coerceAtLeast(1) }

    val bitmap = remember(text, sizePx, weight, italic, widthPx, maxLines) {
        val paint = widgetTextPaint(context, sizePx, weight, italic, AppFont.Inter)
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
        // Slanted letters lean out of their own width.
        val lean = if (italic) ceil(sizePx * 0.14f).toInt() else 0
        // The font leaves room above capitals that the small widget tiles can't spare.
        val trim = (sizePx * TRIM_TOP).toInt()
        Bitmap.createBitmap(used + lean, (layout.height - trim).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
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
internal fun widgetTextPaint(context: Context, sizePx: Float, weight: Int, italic: Boolean = false, font: AppFont = appFont): TextPaint =
    TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = sizePx
        if (font != AppFont.Inter) {
            typeface = if (weight >= 700) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            return@apply
        }
        typeface = ResourcesCompat.getFont(context, AppFont.Inter.resId)
        // The display cut keeps large numbers tight; small labels need the roomier text cut.
        val opsz = if (sizePx >= DISPLAY_SIZE_DP * context.resources.displayMetrics.density) 32 else 14
        fontVariationSettings = "'wght' ${weight.coerceIn(100, AppFont.Inter.maxWeight)}, 'opsz' $opsz"
        // Inter's italic is a slanted upright, so slanting it here saves a second font file.
        if (italic) textSkewX = -0.165f
    }
