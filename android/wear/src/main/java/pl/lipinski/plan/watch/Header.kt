package pl.lipinski.plan.watch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text

/** Coloured top of each screen: navy, or the landscape that follows the time of day. */
@Composable
fun Header(title: String, subtitle: String, done: Int?, total: Int, hour: Int) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth()) {
        if (look.green) Landscape(skyAt(hour), Modifier.matchParentSize())
        else Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to look.head, 0.55f to look.head, 1f to Color.Black)))
        Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title, color = Color.White, fontFamily = look.titleFont, fontSize = look.titleSize, lineHeight = look.titleSize * 1.15f,
                fontWeight = if (look.green) FontWeight.Normal else FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Text(subtitle, color = look.headMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
            if (done != null && total > 0) {
                Spacer(Modifier.height(7.dp))
                Box(
                    Modifier.width(92.dp).height(5.dp).clip(CircleShape).background(look.track)
                        .clearAndSetSemantics { contentDescription = "Zrobione $done z $total" },
                ) {
                    Box(Modifier.fillMaxWidth(done.toFloat() / total).fillMaxHeight().clip(CircleShape).background(look.fill))
                }
            }
        }
    }
}

private class Scene(val sky: Color, val sun: Color, val sunX: Float, val sunY: Float, val far: Color, val middle: Color)

// The same landscapes as in src/themes.css (dark theme).
private val SCENES = mapOf(
    Sky.MORNING to Scene(Color(0xFF9A6E33), Color(0xFFC94A30), 0.80f, 0.30f, Color(0xFF5F8A72), Color(0xFF2F6F5B)),
    Sky.DAY to Scene(Color(0xFF467879), Color(0xFFF0B94A), 0.78f, 0.28f, Color(0xFF5E927A), Color(0xFF33735A)),
    Sky.EVENING to Scene(Color(0xFF85506A), Color(0xFFFBE3C4), 0.20f, 0.36f, Color(0xFF5E4172), Color(0xFF2F5F5A)),
    Sky.NIGHT to Scene(Color(0xFF23224A), Color(0xFFF3E6C4), 0.79f, 0.32f, Color(0xFF46407A), Color(0xFF234D55)),
)

@Composable
private fun Landscape(sky: Sky, modifier: Modifier) {
    val s = SCENES.getValue(sky)
    val hills = remember {
        listOf(
            "M0 84C60 52 118 50 178 78S310 104 390 58V130H0z",
            "M0 104C80 78 150 108 226 96S340 76 390 92V130H0z",
            "M0 116C90 96 190 122 260 114S350 104 390 110V131H0z",
        ).map { PathParser().parsePathString(it).toPath() }
    }
    Canvas(modifier.clipToBounds()) {
        drawRect(s.sky)
        drawCircle(s.sun, radius = 13.dp.toPx(), center = Offset(size.width * s.sunX, size.height * s.sunY))
        scale(size.width / 390f, size.height / 130f, pivot = Offset.Zero) {
            drawPath(hills[0], s.far)
            drawPath(hills[1], s.middle)
            drawPath(hills[2], Color(0xFF12382F))
        }
        drawRect(Brush.verticalGradient(0.82f to Color.Transparent, 1f to Color.Black))
    }
}
