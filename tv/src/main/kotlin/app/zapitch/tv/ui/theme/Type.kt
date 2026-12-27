package app.zapitch.tv.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography
import app.zapitch.tv.R

private const val TITLE_WIDTH = 112f

/** Providers write long names in capitals. This narrow, they take no more room than in the system font. */
private const val TEXT_WIDTH = 93f

@OptIn(ExperimentalTextApi::class)
private fun archivo(
    weight: FontWeight,
    width: Float,
) = Font(
    R.font.archivo,
    weight,
    variationSettings =
        FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.width(width)),
)

/** Reads as text: lists, details, buttons. One file holds every weight, so each adds no download. */
private val textFont =
    FontFamily(
        archivo(FontWeight.Normal, TEXT_WIDTH),
        archivo(FontWeight.Medium, TEXT_WIDTH),
        archivo(FontWeight.SemiBold, TEXT_WIDTH),
    )

/** Wide and bold, for the one thing a screen is about, read from across the room. */
private val titleFont = FontFamily(archivo(FontWeight.Bold, TITLE_WIDTH))

/** Digits of one width, so times and counts don't shake as they change. */
private const val EVEN_DIGITS = "tnum"

private fun title(
    size: Int,
    line: Int,
) = TextStyle(
    fontFamily = titleFont,
    fontWeight = FontWeight.Bold,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontFeatureSettings = EVEN_DIGITS,
)

private fun text(
    size: Int,
    line: Int,
    weight: FontWeight,
) = TextStyle(
    fontFamily = textFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontFeatureSettings = EVEN_DIGITS,
)

internal val zapitchTypography =
    Typography(
        displayLarge = title(54, 58),
        displayMedium = title(44, 48),
        displaySmall = title(36, 42),
        headlineLarge = title(32, 38),
        headlineMedium = title(27, 33),
        headlineSmall = title(23, 29),
        titleLarge = title(21, 27),
        // Rows of lists, a weight below their headings.
        titleMedium = text(16, 22, FontWeight.Medium),
        titleSmall = text(14, 20, FontWeight.SemiBold),
        bodyLarge = text(16, 23, FontWeight.Normal),
        bodyMedium = text(14, 20, FontWeight.Normal),
        bodySmall = text(12, 16, FontWeight.Normal),
        labelLarge = text(14, 20, FontWeight.Medium),
        labelMedium = text(12, 16, FontWeight.Medium),
        labelSmall = text(11, 16, FontWeight.Medium),
    )
