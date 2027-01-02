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
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/**
 * Creates a Google Sans Flex [Font] with specific variable font axes:
 * - weight ('wght'): 100..1000
 * - rond ('ROND'): 0..100 (corner roundness)
 * - grad ('GRAD'): font grade; this font has none, so it changes nothing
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
) = Font(
    resId = R.font.google_sans_flex,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight.coerceIn(100, 1000)),
        FontVariation.Setting("ROND", rond.coerceIn(0f, 100f)),
        FontVariation.Setting("GRAD", grad.coerceIn(-200f, 150f)),
        FontVariation.Setting("opsz", opsz.coerceIn(6f, 144f)),
        FontVariation.Setting("wdth", wdth.coerceIn(25f, 150f)),
        FontVariation.Setting("slnt", slnt.coerceIn(-10f, 0f)),
    )
)

/** Every weight of the app's font. */
private fun appFontFamily() = FontFamily(
    (100..900 step 100).map { flexFont(FontWeight(it)) }
)

/** Generates a dynamic [FontFamily]; see [flexFont] for the axes. */
fun flexFontFamily(
    weight: Int = 400,
    rond: Float = 0f,
    grad: Float = 0f,
    opsz: Float = 16f,
    wdth: Float = 100f,
    slnt: Float = 0f,
): FontFamily = FontFamily(flexFont(FontWeight(weight.coerceIn(100, 1000)), rond, grad, opsz, wdth, slnt))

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
    val qWeight = weight.coerceIn(100, 1000)
    val qRond = (rond.coerceIn(0f, 100f) * 2f).toInt() / 2f
    val qGrad = (grad.coerceIn(-200f, 150f) * 2f).toInt() / 2f
    val qOpsz = (opsz.coerceIn(6f, 144f) * 2f).toInt() / 2f
    val qWdth = (wdth.coerceIn(25f, 150f) * 2f).toInt() / 2f
    val qSlnt = (slnt.coerceIn(-10f, 0f) * 2f).toInt() / 2f

    return remember(qWeight, qRond, qGrad, qOpsz, qWdth, qSlnt) {
        flexFontFamily(qWeight, qRond, qGrad, qOpsz, qWdth, qSlnt)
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
) {
    val fontFamily = rememberFlexFontFamily(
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
        style = style.copy(fontFamily = fontFamily),
        color = color,
        textAlign = textAlign,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
    )
}

private val base = Typography()

/** With [hyphenate], a word too long for its line breaks between syllables, for large text. */
fun appTypography(hyphenate: Boolean): Typography {
    val family = appFontFamily()

    fun TextStyle.inAppFont(): TextStyle = copy(
        fontFamily = family,
        hyphens = if (hyphenate) Hyphens.Auto else Hyphens.None,
    )

    // Headings are smaller than Material's, so that they don't compete with the numbers.
    return Typography(
        displayLarge = base.displayLarge.inAppFont(),
        displayMedium = base.displayMedium.inAppFont(),
        displaySmall = base.displaySmall.inAppFont(),
        headlineLarge = base.headlineLarge.inAppFont().copy(fontSize = 28.sp, lineHeight = 34.sp),
        headlineMedium = base.headlineMedium.inAppFont().copy(fontSize = 24.sp, lineHeight = 30.sp),
        headlineSmall = base.headlineSmall.inAppFont().copy(fontSize = 20.sp, lineHeight = 26.sp),
        titleLarge = base.titleLarge.inAppFont().copy(fontSize = 18.sp, lineHeight = 24.sp),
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
