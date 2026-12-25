package pl.lipinski.plan.watch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders as El
import androidx.wear.protolayout.ModifiersBuilders as Mod
import androidx.wear.protolayout.ResourceBuilders
import java.io.ByteArrayOutputStream
import kotlin.math.min

// The tile is drawn by the watch's own system from this description, so it cannot use the app's fonts or Compose.
// The top (landscape or navy, and the title in the app's font) is therefore sent as a ready picture.

private fun d(v: Float) = DimensionBuilders.dp(v)
private fun s(v: Float) = DimensionBuilders.sp(v)
private fun c(v: Color) = argb(v.toArgb())

const val EXTRA_OPEN = "open"
const val OPEN_ADD = "add"

class TileLayout(private val packageName: String, private val screen: DeviceParameters) {
    private val w = screen.screenWidthDp.toFloat()
    private val h = min(screen.screenHeightDp, screen.screenWidthDp).toFloat()
    /** Galaxy Watch 8 Classic is about 206 dp wide; anything above that goes to the top, the rows and the bottom. */
    private val spare = (h - 206f).coerceIn(-14f, 40f)
    private val top = 51f + spare * 0.3f
    private val row = 48f + spare * 0.2f
    private val button = 40f + spare * 0.1f

    fun layout(green: Boolean, sky: Sky, face: TileFace, taps: Int, undo: Boolean): El.Layout {
        val look = lookOf(green)
        return page(look, headId(green, sky), face.done, face.total) {
            it.addContent(head(look, face))
                .addContent(box(expand(), expand(), middle(look, face, taps)))
                .addContent(buttons(look, if (undo) undoId(taps) else null))
                .addContent(gap(9f + spare * 0.2f))
        }
    }

    /** Before the first list from the phone. */
    fun noList(): El.Layout {
        val look = lookOf(false)
        return page(look, headId(false, Sky.DAY), 0, 0) {
            it.addContent(gap(top))
                .addContent(
                    box(
                        expand(), expand(),
                        column(text("Otwórz Plan na telefonie", look.text, 16f, bold = true, lines = 3), gap(4f), text("Lista pojawi się tu sama.", look.muted, 13f, lines = 2)),
                        Mod.Modifiers.Builder().setClickable(tap("open", open())).setPadding(Mod.Padding.Builder().setStart(d(24f)).setEnd(d(24f)).setBottom(d(24f)).build()).build(),
                    ),
                )
        }
    }

    private fun page(look: Look, head: String, done: Int, total: Int, fill: (El.Column.Builder) -> Unit): El.Layout {
        val content = El.Column.Builder().setWidth(expand()).setHeight(expand()).setHorizontalAlignment(El.HORIZONTAL_ALIGN_CENTER)
        fill(content)
        val root = El.Box.Builder().setWidth(expand()).setHeight(expand()).setVerticalAlignment(El.VERTICAL_ALIGN_TOP)
            .addContent(image(head, w, HEAD))
        if (total > 0) root.addContent(ring(look, done, total))
        return El.Layout.Builder().setRoot(root.addContent(content.build()).build()).build()
    }

    /** Progress of the whole day around the edge. */
    private fun ring(look: Look, done: Int, total: Int): El.LayoutElement {
        fun arc(part: Float, color: Color) = El.Arc.Builder().setAnchorAngle(degrees(0f)).setAnchorType(El.ARC_ANCHOR_START)
            .addContent(El.ArcLine.Builder().setLength(degrees(360f * part)).setThickness(d(4f)).setColor(c(color)).build())
        val box = El.Box.Builder().setWidth(expand()).setHeight(expand())
            .setModifiers(
                Mod.Modifiers.Builder().setPadding(Mod.Padding.Builder().setAll(d(2f)).build())
                    .setSemantics(says("Zrobione $done z $total")).build(),
            )
            .addContent(arc(1f, look.track).build())
        if (done > 0) box.addContent(arc(done.toFloat() / total, look.fill).build())
        return box.build()
    }

    private fun head(look: Look, face: TileFace): El.LayoutElement {
        val line = when {
            face.total == 0 -> ""
            face.late > 0 -> "${face.done} z ${face.total} · ${late(face.late)}"
            else -> "${face.done} z ${face.total}"
        }
        return El.Box.Builder().setWidth(d(w * 0.72f)).setHeight(d(top)).setVerticalAlignment(El.VERTICAL_ALIGN_BOTTOM)
            .setModifiers(
                Mod.Modifiers.Builder().setClickable(tap("open", open())).setSemantics(says("Dziś $line, otwórz Plan"))
                    .setPadding(Mod.Padding.Builder().setBottom(d(3f)).build()).build(),
            )
            .addContent(text(line, look.headMuted, 12f))
            .build()
    }

    private fun middle(look: Look, face: TileFace, taps: Int): El.LayoutElement {
        if (face.items.isEmpty()) return when {
            face.total == 0 -> text("Na dziś nic nie ma", look.muted, 15f, lines = 2)
            else -> column(
                circle(look.accent, 40f, icon("check", look.onAccent, 26f)),
                gap(6f),
                text(if (face.done == face.total) "Wszystko zrobione" else "Na dziś to wszystko", look.text, 15f, bold = true),
            )
        }
        val rows = El.Column.Builder().setHorizontalAlignment(El.HORIZONTAL_ALIGN_CENTER)
        face.items.forEachIndexed { i, item ->
            if (i > 0) rows.addContent(gap(4f))
            rows.addContent(item(look, item, taps))
        }
        return rows.build()
    }

    /** The whole row ticks, like in the app. */
    private fun item(look: Look, item: TileItem, taps: Int): El.LayoutElement {
        val strong: Color
        val soft: Color
        var prefix: Pair<String, Color>? = null
        when (item) {
            is TileItem.OfRoutine -> look.part(item.routine.part).let { strong = it.first; soft = it.second }
            is TileItem.OfTask -> {
                strong = look.project(item.task.color)
                soft = look.card
                prefix = if (item.late) short(item.task.due!!) to look.danger else item.task.time?.let { it to look.accent }
            }
        }
        val name = El.Spannable.Builder().setMaxLines(2).setOverflow(El.TEXT_OVERFLOW_ELLIPSIZE).setLineHeight(s(16.5f))
            .setMultilineAlignment(El.HORIZONTAL_ALIGN_START)
        prefix?.let { (t, color) -> name.addSpan(span("$t ", color, true)) }
        name.addSpan(span(item.title, look.text, false))
        val ring = El.Box.Builder().setWidth(d(22f)).setHeight(d(22f)).setModifiers(
            Mod.Modifiers.Builder().setBackground(round(soft, 11f))
                .setBorder(Mod.Border.Builder().setWidth(d(2.5f)).setColor(c(strong)).build()).build(),
        ).build()
        return El.Row.Builder().setWidth(d(w - 28f)).setHeight(d(row)).setVerticalAlignment(El.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                Mod.Modifiers.Builder().setBackground(round(soft, row / 2))
                    .setClickable(tap(tapId(item, taps), ActionBuilders.LoadAction.Builder().build()))
                    .setSemantics(says("Odhacz: ${prefix?.let { it.first + " " } ?: ""}${item.title}"))
                    .setPadding(Mod.Padding.Builder().setStart(d(11f)).setEnd(d(14f)).build()).build(),
            )
            .addContent(ring).addContent(gap(9f)).addContent(
                El.Box.Builder().setWidth(expand()).setHeight(expand()).setHorizontalAlignment(El.HORIZONTAL_ALIGN_START).addContent(name.build()).build(),
            )
            .build()
    }

    /** Dictate a new task; for a moment after a tick also: take it back. */
    private fun buttons(look: Look, undo: String?): El.LayoutElement {
        val size = if (undo == null) button else button - 4f
        val add = Mod.Modifiers.Builder().setBackground(round(look.accent, size / 2)).setClickable(tap("add", open(OPEN_ADD))).setSemantics(says("Podyktuj zadanie"))
        // Two smaller ones sit a little higher: there is less room near the round edge, and the rows above must not move.
        val r = El.Row.Builder().setHeight(d(button)).setVerticalAlignment(El.VERTICAL_ALIGN_TOP)
        if (undo != null) {
            val back = Mod.Modifiers.Builder().setBackground(round(look.track, size / 2))
                .setClickable(tap(undo, ActionBuilders.LoadAction.Builder().build())).setSemantics(says("Cofnij odhaczenie"))
            r.addContent(box(d(size), d(size), icon("undo", look.text, 22f), back.build())).addContent(gap(10f))
        }
        return r.addContent(box(d(size), d(size), icon("mic", look.onAccent, 23f), add.build())).build()
    }

    private fun open(what: String? = null): ActionBuilders.Action {
        val activity = ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(MainActivity::class.java.name)
        if (what != null) activity.addKeyToExtraMapping(EXTRA_OPEN, ActionBuilders.stringExtra(what))
        return ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity.build()).build()
    }

    private fun tap(id: String, action: ActionBuilders.Action) = Mod.Clickable.Builder().setId(id).setOnClick(action).build()
    private fun says(text: String) = Mod.Semantics.Builder().setContentDescription(text).build()
    private fun round(color: Color, radius: Float) =
        Mod.Background.Builder().setColor(c(color)).setCorner(Mod.Corner.Builder().setRadius(d(radius)).build()).build()

    private fun circle(color: Color, size: Float, content: El.LayoutElement) =
        box(d(size), d(size), content, Mod.Modifiers.Builder().setBackground(round(color, size / 2)).build())

    private fun box(
        width: DimensionBuilders.ContainerDimension,
        height: DimensionBuilders.ContainerDimension,
        content: El.LayoutElement,
        modifiers: Mod.Modifiers? = null,
    ): El.LayoutElement = El.Box.Builder().setWidth(width).setHeight(height).apply { if (modifiers != null) setModifiers(modifiers) }.addContent(content).build()

    private fun column(vararg content: El.LayoutElement): El.LayoutElement =
        El.Column.Builder().setHorizontalAlignment(El.HORIZONTAL_ALIGN_CENTER).apply { content.forEach { addContent(it) } }.build()

    private fun gap(size: Float): El.LayoutElement = El.Spacer.Builder().setWidth(d(size)).setHeight(d(size)).build()

    private fun font(size: Float, color: Color, bold: Boolean) = El.FontStyle.Builder().setSize(s(size)).setColor(c(color))
        .setWeight(if (bold) El.FONT_WEIGHT_BOLD else El.FONT_WEIGHT_NORMAL).build()

    private fun span(text: String, color: Color, bold: Boolean) = El.SpanText.Builder().setText(text).setFontStyle(font(14f, color, bold)).build()

    private fun text(text: String, color: Color, size: Float, bold: Boolean = false, lines: Int = 1): El.LayoutElement =
        El.Text.Builder().setText(text).setFontStyle(font(size, color, bold)).setMaxLines(lines)
            .setMultilineAlignment(El.TEXT_ALIGN_CENTER).setOverflow(El.TEXT_OVERFLOW_ELLIPSIZE).build()

    private fun icon(id: String, color: Color, size: Float): El.LayoutElement = El.Image.Builder().setResourceId(id).setWidth(d(size)).setHeight(d(size))
        .setColorFilter(El.ColorFilter.Builder().setTint(c(color)).build()).build()

    private fun image(id: String, width: Float, height: Float): El.LayoutElement =
        El.Image.Builder().setResourceId(id).setWidth(d(width)).setHeight(d(height)).setContentScaleMode(El.CONTENT_SCALE_MODE_FILL_BOUNDS).build()
}

/** "2 zaległe", "5 zaległych" */
fun late(n: Int) = if (n == 1) "1 zaległe" else if (n % 10 in 2..4 && n % 100 !in 12..14) "$n zaległe" else "$n zaległych"

private const val HEAD = 68f
private fun headId(green: Boolean, sky: Sky) = if (green) "head-$sky" else "head-navy"

private val ICONS = mapOf("check" to R.drawable.ic_check, "mic" to R.drawable.ic_mic, "undo" to R.drawable.ic_undo)

fun tileImages(context: Context, screen: DeviceParameters, version: String): ResourceBuilders.Resources {
    val r = ResourceBuilders.Resources.Builder().setVersion(version)
    for ((id, res) in ICONS) r.addIdToImageMapping(
        id,
        ResourceBuilders.ImageResource.Builder()
            .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build()).build(),
    )
    r.addIdToImageMapping(headId(false, Sky.DAY), headPicture(context, screen, false, Sky.DAY))
    for (sky in Sky.entries) r.addIdToImageMapping(headId(true, sky), headPicture(context, screen, true, sky))
    return r.build()
}

private fun headPicture(context: Context, screen: DeviceParameters, green: Boolean, sky: Sky): ResourceBuilders.ImageResource {
    val look = lookOf(green)
    val density = Density(screen.screenDensity, 1f)
    val width = (screen.screenWidthDp * density.density).toInt()
    val height = (HEAD * density.density).toInt()
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        if (green) landscape(sky, sunX = if (sky == Sky.EVENING) 0.29f else 0.71f, sunY = 25.dp, sun = 7.dp, fade = 0.7f)
        else drawRect(Brush.verticalGradient(0f to look.head, 0.5f to look.head, 1f to Color.Black))
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = context.resources.getFont(if (green) R.font.dm_serif else R.font.jakarta_bold)
            textSize = (if (green) 23.sp else 19.sp).toPx()
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        drawContext.canvas.nativeCanvas.drawText("Dziś", size.width / 2, 31.dp.toPx(), pen)
    }
    val png = ByteArrayOutputStream().also { bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    return ResourceBuilders.ImageResource.Builder().setInlineResource(
        ResourceBuilders.InlineImageResource.Builder().setData(png).setWidthPx(width).setHeightPx(height)
            .setFormat(ResourceBuilders.IMAGE_FORMAT_UNDEFINED).build(),
    ).build()
}
