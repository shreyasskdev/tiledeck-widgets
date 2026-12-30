package io.github.shreyasskdev.tiledeck.ui.theme

import io.github.shreyasskdev.tiledeck.R
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow

/**
 * Creates a [Font] from the chosen [AppFont] with specific variable font axes:
 * - weight ('wght'): 100..[AppFont.maxWeight]
 * - rond ('ROND'): 0..100 (corner roundness)
 * - grad ('GRAD'): font grade; neither bundled font has it
 * - opsz ('opsz'): 8..48 (optical size)
 * - wdth ('wdth'): 75..120 (font width / expansion)
 * - slnt ('slnt'): -10..0 (slant / italic)
 */
@OptIn(ExperimentalTextApi::class)
fun flexFont(
    weight: FontWeight,
    rond: Float = 0f,
    grad: Float = 0f,
    opsz: Float = 16f,
    wdth: Float = 100f,
    slnt: Float = 0f,
    font: AppFont = appFont,
) = Font(
    resId = font.resId,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight.coerceIn(100, font.maxWeight)),
        FontVariation.Setting("ROND", rond.coerceIn(0f, 100f)),
        FontVariation.Setting("GRAD", grad.coerceIn(-200f, 150f)),
        FontVariation.Setting("opsz", opsz.coerceIn(6f, 144f)),
        FontVariation.Setting("wdth", wdth.coerceIn(25f, 150f)),
        FontVariation.Setting("slnt", slnt.coerceIn(-10f, 0f)),
    )
)

/** Every weight of [font]. */
private fun fontFamily(font: AppFont, opsz: Float = 16f) = FontFamily(
    (100..900 step 100).map { flexFont(FontWeight(it), opsz = opsz, font = font) }
)

/** Generates a dynamic [FontFamily]; see [flexFont] for the axes. */
fun flexFontFamily(
    weight: Int = 400,
    rond: Float = 0f,
    grad: Float = 0f,
    opsz: Float = 16f,
    wdth: Float = 100f,
    slnt: Float = 0f,
    font: AppFont = appFont,
): FontFamily = FontFamily(flexFont(FontWeight(weight.coerceIn(100, 1000)), rond, grad, opsz, wdth, slnt, font))

/**
 * Remembers a dynamic [FontFamily] with quantized values for smooth composition.
 */
@Composable
fun rememberFlexFontFamily(
    weight: Int = 400,
    rond: Float = 0f,
    grad: Float = 0f,
    opsz: Float = 16f,
    wdth: Float = 100f,
    slnt: Float = 0f,
): FontFamily {
    val font = appFont
    val qWeight = weight.coerceIn(100, font.maxWeight)
    val qRond = (rond.coerceIn(0f, 100f) * 2f).toInt() / 2f
    val qGrad = (grad.coerceIn(-200f, 150f) * 2f).toInt() / 2f
    val qOpsz = (opsz.coerceIn(6f, 144f) * 2f).toInt() / 2f
    val qWdth = (wdth.coerceIn(25f, 150f) * 2f).toInt() / 2f
    val qSlnt = (slnt.coerceIn(-10f, 0f) * 2f).toInt() / 2f

    return remember(font, qWeight, qRond, qGrad, qOpsz, qWdth, qSlnt) {
        flexFontFamily(qWeight, qRond, qGrad, qOpsz, qWdth, qSlnt, font)
    }
}

/**
 * A convenience Text composable configured with custom static variable font parameters across all axes.
 */
@Composable
fun FlexText(
    text: String,
    modifier: Modifier = Modifier,
    weight: Int = 400,
    rond: Float = 0f,
    grad: Float = 0f,
    wdth: Float = 100f,
    slnt: Float = 0f,
    style: TextStyle = LocalTextStyle.current,
    opsz: Float = if (style.fontSize.isSp) style.fontSize.value else 16f,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    /** A percentage, count or mark, set in Geist Mono when the font is Geist. */
    number: Boolean = false,
) {
    val mono = number && appFont == AppFont.Geist
    val fontFamily = if (mono) rememberNumberFamily(weight) else rememberFlexFontFamily(
        weight = weight,
        rond = rond,
        grad = grad,
        opsz = opsz,
        wdth = wdth,
        slnt = slnt,
    )

    Text(
        text = text,
        modifier = modifier,
        style = style.copy(
            fontFamily = fontFamily,
            letterSpacing = when {
                !mono -> style.letterSpacing
                style.fontSize.value >= DISPLAY_SIZE_SP -> (-0.07).em
                else -> (-0.05).em
            },
        ),
        color = color,
        textAlign = textAlign,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
    )
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun rememberNumberFamily(weight: Int): FontFamily = remember(weight) {
    FontFamily(Font(R.font.geist_mono, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight))))
}

private val base = Typography()

/** Geist's large sizes from here up are set tighter. */
private const val DISPLAY_SIZE_SP = 28f
private const val TITLE_SIZE_SP = 19f

/** With [hyphenate], a word too long for its line breaks between syllables, for large text. */
fun appTypography(font: AppFont, hyphenate: Boolean): Typography {
    val family = fontFamily(font)

    fun TextStyle.inAppFont(): TextStyle = copy(
        fontFamily = family,
        hyphens = if (hyphenate) Hyphens.Auto else Hyphens.None,
        // Material's spacing is tuned for Roboto; Geist is already spaced for reading sizes.
        letterSpacing = when {
            font != AppFont.Geist -> letterSpacing
            fontSize.value >= DISPLAY_SIZE_SP -> (-0.035).em
            fontSize.value >= TITLE_SIZE_SP -> (-0.02).em
            else -> 0.em
        },
    )

    return Typography(
        displayLarge = base.displayLarge.inAppFont(),
        displayMedium = base.displayMedium.inAppFont(),
        displaySmall = base.displaySmall.inAppFont(),
        headlineLarge = base.headlineLarge.inAppFont(),
        headlineMedium = base.headlineMedium.inAppFont(),
        headlineSmall = base.headlineSmall.inAppFont(),
        titleLarge = base.titleLarge.inAppFont(),
        titleMedium = base.titleMedium.inAppFont(),
        titleSmall = base.titleSmall.inAppFont(),
        bodyLarge = base.bodyLarge.inAppFont(),
        bodyMedium = base.bodyMedium.inAppFont(),
        bodySmall = base.bodySmall.inAppFont(),
        labelLarge = base.labelLarge.inAppFont(),
        labelMedium = base.labelMedium.inAppFont(),
        labelSmall = base.labelSmall.inAppFont(),

        // Expressive emphasized styles.
        displayLargeEmphasized = base.displayLargeEmphasized.inAppFont(),
        displayMediumEmphasized = base.displayMediumEmphasized.inAppFont(),
        displaySmallEmphasized = base.displaySmallEmphasized.inAppFont(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.inAppFont(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.inAppFont(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.inAppFont(),
        titleLargeEmphasized = base.titleLargeEmphasized.inAppFont(),
        titleMediumEmphasized = base.titleMediumEmphasized.inAppFont(),
        titleSmallEmphasized = base.titleSmallEmphasized.inAppFont(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.inAppFont(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.inAppFont(),
        bodySmallEmphasized = base.bodySmallEmphasized.inAppFont(),
        labelLargeEmphasized = base.labelLargeEmphasized.inAppFont(),
        labelMediumEmphasized = base.labelMediumEmphasized.inAppFont(),
        labelSmallEmphasized = base.labelSmallEmphasized.inAppFont(),
    )
}
