package com.abhiproooo.cartoon.model

/** Tools available in the draw toolbar (Flipaclip-style). */
enum class Tool(val label: String) {
    BRUSH("Brush"),
    ERASER("Eraser"),
    FILL("Fill"),
    SMUDGE("Smudge"),
    BLUR("Blur"),
    EYEDROPPER("Eyedropper"),
    TEXT("Text"),
    MOVE("Move"),
    ZOOM("Zoom"),
}

/** Brush families, values match the C++ BrushType enum. */
enum class BrushType(val code: Int, val label: String) {
    PEN(0, "Pen"),
    PENCIL(1, "Pencil"),
    MARKER(2, "Marker"),
    AIRBRUSH(3, "Airbrush"),
    WATERCOLOR(4, "Watercolor"),
    ERASER(5, "Eraser"),
    SMUDGE(6, "Smudge"),
    BLUR(7, "Blur"),
}

/** A brush preset the user can pick. */
data class Brush(
    val name: String,
    val type: BrushType,
    val size: Float,
    val opacity: Float = 1f,
    val smudge: Float = 0.5f,
    val blur: Float = 0.5f,
    val stabilizer: Float = 0f,
)

/** The built-in brush library. */
object BrushLibrary {
    val brushes = listOf(
        Brush("Ink Pen", BrushType.PEN, 8f),
        Brush("Fine Pen", BrushType.PEN, 3f),
        Brush("Pencil", BrushType.PENCIL, 10f, 0.7f),
        Brush("Marker", BrushType.MARKER, 16f, 0.9f),
        Brush("Airbrush", BrushType.AIRBRUSH, 28f, 0.5f),
        Brush("Watercolor", BrushType.WATERCOLOR, 24f, 0.6f),
        Brush("Eraser", BrushType.ERASER, 20f),
        Brush("Smudge", BrushType.SMUDGE, 24f),
        Brush("Blur", BrushType.BLUR, 24f),
    )
}

/** One layer in the layer stack (shared by all frames). */
data class LayerInfo(
    val id: Long,
    val name: String,
    var visible: Boolean = true,
    var locked: Boolean = false,
    var opacity: Float = 1f,
)

/** One animation frame: a native handle per layer. */
data class Frame(
    val id: Long,
    val handles: MutableList<Long>,
    val hold: Int = 1,
)

/** Onion-skin display mode. */
enum class OnionMode { OFF, PREVIOUS, NEXT, BOTH }

/** Background styles. */
enum class BackgroundStyle { WHITE, BLACK, GRID, PAPER, TRANSPARENT }

/** Text placed on a frame. */
data class TextItem(
    val id: Long,
    val text: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val color: Int,
)
