package pl.lipinski.plan.watch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text as WearText

val Jakarta = FontFamily(Font(R.font.jakarta_medium, FontWeight.Medium), Font(R.font.jakarta_bold, FontWeight.Bold))
val Serif = FontFamily(Font(R.font.dm_serif))

/** Colours of the two styles in their dark versions, taken from src/themes.css. */
class Look(
    val green: Boolean,
    val head: Color,
    val headMuted: Color,
    val track: Color,
    val fill: Color,
    val card: Color,
    val text: Color,
    val muted: Color,
    val check: Color,
    val accent: Color,
    val onAccent: Color,
    private val am: Pair<Color, Color>,
    private val day: Pair<Color, Color>,
    private val pm: Pair<Color, Color>,
    val titleFont: FontFamily,
    val titleSize: TextUnit,
) {
    val danger = Color(0xFFFF8A8A)
    val onPart = Color(0xFF10151F)

    /** strong colour to soft background */
    fun part(p: Part) = when (p) {
        Part.MORNING -> am
        Part.DAY -> day
        Part.EVENING -> pm
        Part.ANY -> check to card
    }

    fun priority(p: Int) = when (p) {
        1 -> Color(0xFFF87171)
        2 -> Color(0xFFF5A54A)
        else -> Color(0xFF7FB0F7)
    }

    /** Project colours are deep; on black they need to be lighter. */
    fun project(hex: String?): Color = try {
        if (hex == null) check else lerp(Color(android.graphics.Color.parseColor(hex)), Color.White, 0.42f)
    } catch (e: IllegalArgumentException) {
        check
    }
}

private val Navy = Look(
    green = false,
    head = Color(0xFF1B3366), headMuted = Color(0xFFB9C6E2), track = Color(0xFF30457A), fill = Color(0xFFE3AA4C),
    card = Color(0xFF18223B), text = Color(0xFFEEF1F8), muted = Color(0xFF9DAAC6), check = Color(0xFF93A0C0),
    accent = Color(0xFFE3AA4C), onAccent = Color(0xFF221803),
    am = Color(0xFFF0BD6B) to Color(0xFF33291A),
    day = Color(0xFF8DB8F2) to Color(0xFF1A2D4D),
    pm = Color(0xFFEC9DB5) to Color(0xFF3A1D2F),
    titleFont = Jakarta, titleSize = 23.sp,
)

private val Green = Look(
    green = true,
    head = Color(0xFF12382F), headMuted = Color(0xFFDDEBE4), track = Color(0xFF2D5A4D), fill = Color(0xFFF2C879),
    card = Color(0xFF162822), text = Color(0xFFEDF4F0), muted = Color(0xFF9BB0A6), check = Color(0xFF8CA59A),
    accent = Color(0xFFF2C879), onAccent = Color(0xFF1F1603),
    am = Color(0xFFF0BD6B) to Color(0xFF2F2716),
    day = Color(0xFF86D1B5) to Color(0xFF17352B),
    pm = Color(0xFFD3AEE6) to Color(0xFF2F2238),
    titleFont = Serif, titleSize = 27.sp,
)

fun lookOf(green: Boolean) = if (green) Green else Navy

val LocalLook = staticCompositionLocalOf { Navy }

@Composable
fun PlanTheme(green: Boolean, content: @Composable () -> Unit) {
    val look = lookOf(green)
    CompositionLocalProvider(LocalLook provides look) {
        MaterialTheme(
            colorScheme = ColorScheme(
                primary = look.accent,
                onPrimary = look.onAccent,
                background = Color.Black,
                onBackground = look.text,
                onSurface = look.text,
            ),
            content = content,
        )
    }
}

/** Text in the app's own font (the wear typography keeps the system one). */
@Composable
fun Text(
    text: String,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    family: FontFamily = Jakarta,
    line: TextUnit = size * 1.25f,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    strike: Boolean = false,
) = WearText(
    text, modifier, color = color, fontSize = size, fontFamily = family, lineHeight = line, letterSpacing = 0.sp,
    fontWeight = if (family == Serif) FontWeight.Normal else if (bold) FontWeight.Bold else FontWeight.Medium,
    textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    textDecoration = if (strike) TextDecoration.LineThrough else null,
)
