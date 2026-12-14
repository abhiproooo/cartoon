package com.abhiproooo.cartoon.model

/** Tools available in the draw toolbar. */
enum class Tool(val label: String) {
    BRUSH("Brush"), ERASER("Eraser"), FILL("Fill"), SMUDGE("Smudge"),
    BLUR("Blur"), EYEDROPPER("Eyedropper"), TEXT("Text"),
    MOVE("Move"), ZOOM("Zoom"), SHAPE("Shape"),
}

/** Brush families — values match the C++ BrushType enum. */
enum class BrushType(val code: Int, val label: String) {
    PEN(0, "Pen"), PENCIL(1, "Pencil"), MARKER(2, "Marker"),
    AIRBRUSH(3, "Airbrush"), WATERCOLOR(4, "Watercolor"),
    ERASER(5, "Eraser"), SMUDGE(6, "Smudge"), BLUR(7, "Blur"),
}

/** A brush preset. */
data class Brush(
    val name: String,
    val type: BrushType,
    val size: Float,
    val opacity: Float = 1f,
    val smudge: Float = 0.5f,
    val blur: Float = 0.5f,
    val stabilizer: Float = 0f,
    val fade: Float = 0f,
)

/** The full brush library. */
object BrushLibrary {
    val brushes = listOf(
        Brush("Ink Pen", BrushType.PEN, 8f),
        Brush("Fine Pen", BrushType.PEN, 3f),
        Brush("Pencil", BrushType.PENCIL, 10f, 0.7f),
        Brush("Marker", BrushType.MARKER, 16f, 0.9f),
        Brush("Airbrush", BrushType.AIRBRUSH, 28f, 0.5f),
        Brush("Watercolor", BrushType.WATERCOLOR, 24f, 0.6f),
        Brush("Eraser", BrushType.ERASER, 20f),
        Brush("Soft Eraser", BrushType.ERASER, 32f, fade = 0.4f),
        Brush("Smudge", BrushType.SMUDGE, 24f),
        Brush("Blur", BrushType.BLUR, 24f),
    )
}

/** One layer in the stack, shared by all frames. */
data class LayerInfo(
    val id: Long,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val glow: Boolean = false,
    val glowColor: Int = -1,
    val glowSize: Float = 6f,
    val glowHardness: Float = 0.5f,
    val pixelSize: Float = 1f,
)

/** One animation frame: a native handle per layer, plus hold duration. */
data class Frame(
    val id: Long,
    val handles: MutableList<Long>,
    val hold: Int = 1,
)

enum class OnionMode { OFF, PREVIOUS, NEXT, BOTH }

/** Background presets. */
enum class BackgroundPreset {
    WHITE, BLACK, TRANSPARENT, PAPER, PATTERNS, SCENES, GRID;

    fun color(): Int = when (this) {
        BLACK, TRANSPARENT -> 0
        PAPER -> android.graphics.Color.rgb(250, 247, 240)
        PATTERNS -> android.graphics.Color.rgb(238, 240, 245)
        SCENES -> android.graphics.Color.rgb(232, 240, 248)
        else -> -1
    }
}

/** Colour-picker modes. */
enum class ColorMode { WHEEL, CLASSIC, HARMONY, VALUE, SWATCH, HEX }

/** Export formats. */
enum class ExportFormat { GIF, MP4, PNG_SEQUENCE, SPRITE_SHEET }

/** Text placed on a frame. */
data class TextItem(
    val id: Long, val text: String, val x: Float, val y: Float,
    val size: Float, val color: Int, val font: String = "Default",
)

/** An audio track on the timeline. */
data class AudioTrack(
    val id: Long, val name: String, val startFrame: Int,
    val durationFrames: Int, val volume: Float = 1f,
    val path: String? = null,
)

/** Project metadata for save/load. */
data class ProjectMeta(
    val name: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val frameCount: Int,
    val layerCount: Int,
    val background: BackgroundPreset,
)
