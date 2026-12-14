package com.abhiproooo.cartoon.model

import android.graphics.Color

/**
 * The app's own assets library — brush presets, colour swatches and background
 * presets. Everything is generated in code, so the app ships no third-party
 * brush files, images or textures.
 */
object AssetLibrary {

    /** High-performance brush presets covering the common animation styles. */
    val brushes: List<Brush> = listOf(
        // --- inking / line art ---
        Brush("Ink Pen", BrushType.PEN, 8f, opacity = 1f, stabilizer = 0.15f),
        Brush("Fine Liner", BrushType.PEN, 3f),
        Brush("Bold Marker", BrushType.MARKER, 18f, opacity = 0.95f, stabilizer = 0.2f),
        Brush("Sketch Pencil", BrushType.PENCIL, 9f, opacity = 0.65f),
        Brush("Charcoal", BrushType.PENCIL, 16f, opacity = 0.8f),
        // --- painting ---
        Brush("Airbrush", BrushType.AIRBRUSH, 30f, opacity = 0.45f),
        Brush("Soft Airbrush", BrushType.AIRBRUSH, 46f, opacity = 0.3f),
        Brush("Watercolor", BrushType.WATERCOLOR, 26f, opacity = 0.6f),
        Brush("Wet Wash", BrushType.WATERCOLOR, 40f, opacity = 0.45f),
        Brush("Flat Marker", BrushType.MARKER, 24f, opacity = 0.9f),
        // --- editing ---
        Brush("Eraser", BrushType.ERASER, 22f),
        Brush("Soft Eraser", BrushType.ERASER, 36f, opacity = 0.6f, fade = 0.5f),
        Brush("Smudge", BrushType.SMUDGE, 26f, smudge = 0.6f),
        Brush("Blur", BrushType.BLUR, 28f, blur = 0.7f),
    )

    /** Curated colour swatches. */
    val swatches: List<Int> = listOf(
        Color.BLACK, Color.WHITE, Color.rgb(255, 59, 48), Color.rgb(255, 149, 0),
        Color.rgb(255, 204, 0), Color.rgb(52, 199, 89), Color.rgb(0, 199, 190),
        Color.rgb(0, 122, 255), Color.rgb(88, 86, 214), Color.rgb(175, 82, 222),
        Color.rgb(255, 45, 85), Color.rgb(142, 68, 173), Color.rgb(107, 79, 58),
        Color.rgb(160, 82, 45), Color.rgb(47, 79, 79), Color.rgb(112, 128, 144),
        Color.rgb(244, 208, 200), Color.rgb(255, 228, 196), Color.rgb(255, 218, 185),
        Color.rgb(220, 20, 60), Color.rgb(138, 43, 226), Color.rgb(70, 130, 180),
    )

    /** Background paper/pattern colours. */
    val backgroundPresets: List<Pair<String, Int>> = listOf(
        "White" to Color.WHITE,
        "Black" to Color.BLACK,
        "Paper" to Color.rgb(250, 247, 240),
        "Pattern" to Color.rgb(238, 240, 245),
        "Scene" to Color.rgb(232, 240, 248),
        "Transparent" to Color.TRANSPARENT,
    )

    /** Standard canvas sizes. */
    val canvasSizes: List<Pair<String, Pair<Int, Int>>> = listOf(
        "Small" to (540 to 540),
        "Medium" to (720 to 720),
        "Large" to (1080 to 1080),
        "Portrait" to (720 to 1280),
        "Landscape" to (1280 to 720),
    )

    fun brushNamed(name: String): Brush = brushes.find { it.name == name } ?: brushes[0]
}
