package ch.widmedia.tageswert.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.widmedia.tageswert.R
import kotlin.math.floor

// ── Farben ──────────────────────────────────────────────────────────────────
val Chamois       = Color(0xFFF5EDD6)     // warm parchment background
val DeepForest    = Color(0xFF1A3A2E)     // primary dark green
val SageGreen     = Color(0xFF4A7C59)     // primary variant
val MossLight     = Color(0xFFB8D4C0)     // secondary
val Terracotta    = Color(0xFFC4673A)     // accent / rated high
val GoldAmber     = Color(0xFFD4A843)     // rating accent
val SlateGray     = Color(0xFF5A5F60)     // secondary text
val LightChamois  = Color(0xFFEEE4CC)     // calendar: no entry
val ErrorRed      = Color(0xFFB53A2A)
val Surface       = Color(0xFFFBF7EE)
val CardBg        = Color(0xFFFFFFFF)
val DividerColor  = Color(0xFFE0D8C8)
val DarkBlue      = Color(0xFF1E3A5F)     // dark blue-ish
val LightBlue     = Color(0xFF8FA9C4)     // light blue-ish

// Rating colors (1=red, 10=green)
fun ratingColor(rating: Int): Color = when (rating) {
    1    -> Color(0xFFB53A2A) // deep red
    2    -> Color(0xFFC94A32) // red-orange
    3    -> Color(0xFFD95B3B) // warm orange
    4    -> Color(0xFFE08235) // golden orange
    5    -> Color(0xFFE8A930) // amber
    6    -> Color(0xFFD2B53C) // yellow-gold
    7    -> Color(0xFF8BBB5A) // sage green
    8    -> Color(0xFF63AB62) // light moss
    9    -> Color(0xFF3A9B6F) // forest green
    10   -> Color(0xFF1A7A54) // deep forest
    else -> SlateGray         // fallback
}

// Continuous rating color: blends between the two neighboring rating colors,
// e.g. 7.5 lies halfway between the colors for 7 and 8.
fun ratingColor(rating: Double): Color {
    if (rating.isNaN()) return SlateGray
    val clamped = rating.coerceIn(1.0, 10.0)
    val lower = floor(clamped).toInt()
    if (lower >= 10) return ratingColor(10)
    val fraction = (clamped - lower).toFloat()
    return lerp(ratingColor(lower), ratingColor(lower + 1), fraction)
}

// ── Fonts ────────────────────────────────────────────────────────────────────
val RalewayFamily = FontFamily(
    Font(R.font.raleway_regular, FontWeight.Normal),
    Font(R.font.raleway_regular, FontWeight.SemiBold),
    Font(R.font.raleway_regular, FontWeight.Bold),
)

val NunitoFamily = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_regular, FontWeight.SemiBold),
    Font(R.font.nunito_regular, FontWeight.Bold),
)

// ── Typography ───────────────────────────────────────────────────────────────
val TagesWertTypography = androidx.compose.material3.Typography(
    displayLarge = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
    ),
    displayMedium = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = RalewayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
    ),
)

// ── Color Scheme ─────────────────────────────────────────────────────────────
val TagesWertColorScheme = lightColorScheme(
    primary          = SageGreen,
    onPrimary        = Color.White,
    primaryContainer = MossLight,
    onPrimaryContainer = DeepForest,
    secondary        = Terracotta,
    onSecondary      = Color.White,
    secondaryContainer = Color(0xFFFFDDD0),
    onSecondaryContainer = Color(0xFF4A1A0A),
    tertiary         = GoldAmber,
    background       = Chamois,
    onBackground     = DeepForest,
    surface          = Surface,
    onSurface        = DeepForest,
    surfaceVariant   = LightChamois,
    onSurfaceVariant = SlateGray,
    outline          = DividerColor,
    error            = ErrorRed,
    onError          = Color.White,
)

// ── Theme Composable ──────────────────────────────────────────────────────────
@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to DeepForest,
                        0.6f to SageGreen.copy(alpha = 0.85f),
                        1.0f to Color(0xFF2D6B4A)
                    )
                )
            )
    ) {
        content()
    }
}

@Composable
fun TagesWertTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TagesWertColorScheme,
        typography  = TagesWertTypography,
        content     = content
    )
}

// ── Shared Layout Settings ──────────────────────────────────────────────────
object AppCardDefaults {
    val elevation = 2.dp
    
    val cornerRadius = 16.dp
    val largeCornerRadius = 24.dp

    val shape = RoundedCornerShape(cornerRadius)
    val largeShape = RoundedCornerShape(largeCornerRadius)
    val smallShape = RoundedCornerShape(16.dp)

    @Composable
    fun colors() = androidx.compose.material3.CardDefaults.cardColors(
        containerColor = CardBg
    )
    
    @Composable
    fun defaultElevation() = androidx.compose.material3.CardDefaults.cardElevation(
        defaultElevation = elevation
    )
    
    @Composable
    fun highElevation() = androidx.compose.material3.CardDefaults.cardElevation(
        defaultElevation = 8.dp
    )
}

/**
 * Custom Button design for the App.
 * Standardizes:
 * - Font: Raleway (via labelLarge)
 * - Size: 14sp
 * - Colors: DeepForest text/icon/border, White(12%) background
 * - Shape: 16dp Rounded
 * - Border: 1dp solid
 * - Padding: 16dp horizontal, 10dp vertical
 */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.White.copy(alpha = 0.12f),
    contentColor: Color = DeepForest,
    borderColor: Color = DeepForest,
    content: @Composable RowScope.() -> Unit
) {
    val disabledAlpha = 0.38f
    val finalContentColor = if (enabled) contentColor else contentColor.copy(alpha = disabledAlpha)
    
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = AppCardDefaults.smallShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (enabled) containerColor else Color.White.copy(alpha = 0.05f),
            contentColor = finalContentColor,
            disabledContainerColor = Color.White.copy(alpha = 0.05f),
            disabledContentColor = contentColor.copy(alpha = disabledAlpha)
        ),
        border = BorderStroke(
            1.0.dp,
            if (enabled) borderColor else borderColor.copy(alpha = disabledAlpha)
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        content = {
            CompositionLocalProvider(LocalContentColor provides finalContentColor) {
                ProvideTextStyle(value = MaterialTheme.typography.labelLarge) {
                    content()
                }
            }
        }
    )
}
