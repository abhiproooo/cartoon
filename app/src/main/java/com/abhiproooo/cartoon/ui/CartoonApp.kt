package com.abhiproooo.cartoon.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.abhiproooo.cartoon.engine.CartoonState
import com.abhiproooo.cartoon.engine.NativeEngine
import com.abhiproooo.cartoon.export.Exporter
import com.abhiproooo.cartoon.model.BackgroundStyle
import com.abhiproooo.cartoon.model.BrushLibrary
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.Tool
import kotlinx.coroutines.delay

/** The whole editor: top bar, tools, canvas, side panels and timeline. */
@Composable
fun CartoonApp(state: CartoonState) {
    val context = LocalContext.current
    var showBrushes by remember { mutableStateOf(true) }
    var showLayers by remember { mutableStateOf(false) }
    var showColor by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textValue by remember { mutableStateOf(TextFieldValue("")) }
    val canvasRef = remember { mutableStateOf<DrawingCanvas?>(null) }
    val clipboard = remember { mutableStateOf<IntArray?>(null) }

    // Playback loop.
    LaunchedEffect(state.playing, state.fps, state.frames.size) {
        if (state.playing) {
            while (state.playing) {
                delay(1000L / state.fps.coerceAtLeast(1))
                state.selectFrame((state.currentFrame + 1) % state.frames.size)
                canvasRef.value?.refresh()
            }
        }
    }

    val gifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/gif")
    ) { uri ->
        uri?.let {
            val frames = state.frames.map { f ->
                NativeEngine.render(
                    state.width, state.height, f, state.layers, emptyList(), 0f,
                    state.backgroundColor(), null,
                )
            }
            val delayCs = 100 / state.fps.coerceAtLeast(1)
            context.contentResolver.openOutputStream(it)?.use { out ->
                out.write(Exporter.exportGif(frames, delayCs))
            }
        }
    }

    CartoonTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                TopBar(
                    state,
                    onUndo = { state.undo(); canvasRef.value?.refresh() },
                    onRedo = { state.redo(); canvasRef.value?.refresh() },
                    onExport = { showExport = true },
                    onToggleBrushes = { showBrushes = !showBrushes },
                    onToggleLayers = { showLayers = !showLayers },
                    onToggleColor = { showColor = !showColor },
                )

                Row(Modifier.fillMaxWidth().weight(1f)) {
                    ToolRail(state, showBrushes, showLayers, showColor,
                        onBrushes = { showBrushes = !showBrushes },
                        onLayers = { showLayers = !showLayers },
                        onColor = { showColor = !showColor },
                    )

                    Box(Modifier.weight(1f).fillMaxSize()) {
                        AndroidView(
                            factory = { ctx ->
                                DrawingCanvas(ctx).also { view ->
                                    view.state = state
                                    view.onColorPicked = { state.color = it }
                                    view.onTextRequested = { x, y -> showText = x to y }
                                    canvasRef.value = view
                                }
                            },
                            update = { view ->
                                view.state = state
                                view.refresh()
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (showBrushes) BrushPanel(state, Modifier.width(220.dp))
                    if (showLayers) LayersPanel(state, Modifier.width(220.dp))
                    if (showColor) ColorPanel(state, Modifier.width(220.dp))
                }

                Timeline(
                    state,
                    onRefresh = { canvasRef.value?.refresh() },
                    onCopy = { clipboard.value = state.copyFrame() },
                    onPaste = { clipboard.value?.let { state.pasteFrame(pixels = it); canvasRef.value?.refresh() } },
                )
            }

            // ---- dialogs ----
            if (showExport) {
                ExportDialog(
                    onDismiss = { showExport = false },
                    onGif = { gifLauncher.launch("${state.projectName}.gif") },
                )
            }
            showText?.let { (x, y) ->
                TextDialog(
                    value = textValue,
                    onValue = { textValue = it },
                    onConfirm = {
                        canvasRef.value?.commitText(
                            textValue.text, x, y, state.brushSize * 6f, state.color,
                        )
                        showText = null
                    },
                    onDismiss = { showText = null },
                )
            }
        }
    }

    // recompose canvas whenever frame/selection changes
    LaunchedEffect(state.currentFrame, state.frames.size, state.onionMode, state.backgroundStyle) {
        canvasRef.value?.refresh()
    }
}

@Composable
private fun TopBar(
    s: CartoonState,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onExport: () -> Unit,
    onToggleBrushes: () -> Unit,
    onToggleLayers: () -> Unit,
    onToggleColor: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🎬 Cartoon", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = s.projectName,
            onValueChange = { s.projectName = it },
            modifier = Modifier.width(160.dp).height(48.dp),
            singleLine = true,
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onUndo) { Icon(Icons.Default.Undo, "Undo") }
        IconButton(onClick = onRedo) { Icon(Icons.Default.Redo, "Redo") }
        IconButton(onClick = { s.onionMode = when (s.onionMode) {
            OnionMode.OFF -> OnionMode.PREVIOUS
            OnionMode.PREVIOUS -> OnionMode.BOTH
            OnionMode.BOTH -> OnionMode.NEXT
            OnionMode.NEXT -> OnionMode.OFF
        } }) {
            Icon(Icons.Default.Layers, "Onion skin")
        }
        IconButton(onClick = { s.playing = !s.playing }) {
            Icon(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play")
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onToggleBrushes) { Icon(Icons.Default.Brush, "Brushes") }
        IconButton(onClick = onToggleColor) { Icon(Icons.Default.Palette, "Color") }
        IconButton(onClick = onToggleLayers) { Icon(Icons.Default.Layers, "Layers") }
        IconButton(onClick = onExport) { Icon(Icons.Default.Movie, "Export") }
    }
}

@Composable
private fun ToolRail(
    s: CartoonState,
    showBrushes: Boolean,
    showLayers: Boolean,
    showColor: Boolean,
    onBrushes: () -> Unit,
    onLayers: () -> Unit,
    onColor: () -> Unit,
) {
    Column(
        Modifier.background(MaterialTheme.colorScheme.surface).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ToolButton(Icons.Default.Brush, "Brush", s.tool == Tool.BRUSH) { s.setTool(Tool.BRUSH) }
        ToolButton(Icons.Default.Edit, "Eraser", s.tool == Tool.ERASER) { s.setTool(Tool.ERASER) }
        ToolButton(Icons.Default.FormatColorFill, "Fill", s.tool == Tool.FILL) { s.setTool(Tool.FILL) }
        ToolButton(Icons.Default.Brush, "Smudge", s.tool == Tool.SMUDGE) { s.setTool(Tool.SMUDGE) }
        ToolButton(Icons.Default.Brush, "Blur", s.tool == Tool.BLUR) { s.setTool(Tool.BLUR) }
        ToolButton(Icons.Default.Palette, "Eyedropper", s.tool == Tool.EYEDROPPER) { s.setTool(Tool.EYEDROPPER) }
        ToolButton(Icons.Default.TextFields, "Text", s.tool == Tool.TEXT) { s.setTool(Tool.TEXT) }
        ToolButton(Icons.Default.GridOn, "Grid", s.gridEnabled) { s.gridEnabled = !s.gridEnabled }
        Spacer(Modifier.height(4.dp))
        ToolButton(Icons.Default.Brush, "Brush panel", showBrushes, onBrushes)
        ToolButton(Icons.Default.Palette, "Color", showColor, onColor)
        ToolButton(Icons.Default.Layers, "Layers", showLayers, onLayers)
    }
}

@Composable
private fun ToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, click: () -> Unit) {
    IconButton(
        onClick = click,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent)
            .border(1.dp, if (active) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp)),
    ) { Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun BrushPanel(s: CartoonState, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(8.dp)) {
        Text("Brushes", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        BrushLibrary.brushes.forEach { b ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (s.brush.name == b.name) MaterialTheme.colorScheme.primary.copy(0.25f) else Color.Transparent)
                    .clickable { s.setBrush(b) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(18.dp).background(Color(b.name.hashCode() or 0xFF000000.toInt())))
                Spacer(Modifier.width(8.dp))
                Text(b.name)
            }
        }
        Spacer(Modifier.height(12.dp))
        LabeledSlider("Size", s.brushSize, 1f, 120f) { s.brushSize = it }
        LabeledSlider("Opacity", s.opacity, 0f, 1f) { s.opacity = it }
        LabeledSlider("Stabilizer", s.stabilizer, 0f, 0.9f) { s.stabilizer = it }
        LabeledSlider("Smudge", s.brush.smudge, 0f, 1f) { s.brush = s.brush.copy(smudge = it) }
        LabeledSlider("Blur", s.brush.blur, 0f, 1f) { s.brush = s.brush.copy(blur = it) }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, from: Float, to: Float, change: (Float) -> Unit) {
    Text("$label: ${"%.2f".format(value)}", style = MaterialTheme.typography.labelSmall)
    Slider(value = value, onValueChange = change, valueRange = from..to)
}

@Composable
private fun ColorPanel(s: CartoonState, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(8.dp)) {
        Text("Color", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        val presets = listOf(
            0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF3B30.toInt(), 0xFFFF9500.toInt(),
            0xFFFFCC00.toInt(), 0xFF34C759.toInt(), 0xFF00C7BE.toInt(), 0xFF007AFF.toInt(),
            0xFF5856D6.toInt(), 0xFFAF52DE.toInt(), 0xFFFF2D55.toInt(), 0xFF8E44AD.toInt(),
            0xFF6B4F3A.toInt(), 0xFFA0522D.toInt(), 0xFF2F4F4F.toInt(), 0xFF708090.toInt(),
        )
        presets.chunked(4).forEach { row ->
            Row {
                row.forEach { c ->
                    Box(
                        Modifier.padding(3.dp).size(40.dp).clip(RoundedCornerShape(8.dp))
                            .background(Color(c))
                            .border(2.dp, if (s.color == c) MaterialTheme.colorScheme.primary else Color.DarkGray, RoundedCornerShape(8.dp))
                            .clickable { s.color = c }
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Background", style = MaterialTheme.typography.labelMedium)
        Row {
            BackgroundStyle.entries.forEach { style ->
                Button(onClick = { s.backgroundStyle = style }, modifier = Modifier.padding(2.dp)) {
                    Text(style.name.take(4))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LabeledSlider("Onion opacity", s.onionOpacity, 0f, 1f) { s.onionOpacity = it }
        LabeledSlider("FPS", s.fps.toFloat(), 1f, 30f) { s.fps = it.toInt() }
    }
}

@Composable
private fun LayersPanel(s: CartoonState, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface).padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Layers", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { s.addLayer() }) { Icon(Icons.Default.Add, "Add layer") }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            s.layers.indices.reversed().forEach { index ->
                val layer = s.layers[index]
                Row(
                    Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (index == s.currentLayer) MaterialTheme.colorScheme.primary.copy(0.2f) else Color.Transparent)
                        .clickable { s.currentLayer = index },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { s.toggleLayerVisibility(index) }) {
                        Icon(if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Visibility")
                    }
                    Text(layer.name, Modifier.weight(1f))
                    IconButton(onClick = { s.toggleLayerLock(index) }) {
                        Text(if (layer.locked) "🔒" else "🔓")
                    }
                    IconButton(onClick = { s.deleteLayer(index) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
        Row {
            Button(onClick = { s.addLayer() }) { Text("+ Layer") }
            Spacer(Modifier.width(4.dp))
            Button(onClick = { s.clearLayer() }) { Text("Clear") }
        }
    }
}

@Composable
private fun Timeline(s: CartoonState, onRefresh: () -> Unit, onCopy: () -> Unit, onPaste: () -> Unit) {
    Column(Modifier.fillMaxWidth().height(150.dp).background(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.addFrame(true); onRefresh() }) { Icon(Icons.Default.Add, "Add frame") }
            IconButton(onClick = { s.copyFrame().let { } ; onCopy() }) { Icon(Icons.Default.ContentCopy, "Copy frame") }
            IconButton(onClick = onPaste) { Text("📋") }
            IconButton(onClick = { s.cloneLastFrame(); onRefresh() }) { Text("⧉") }
            IconButton(onClick = { s.deleteFrame(); onRefresh() }) { Icon(Icons.Default.Delete, "Delete frame") }
            IconButton(onClick = { s.playing = !s.playing }) {
                Icon(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play")
            }
            Text("${s.currentFrame + 1}/${s.frames.size}  •  ${s.fps} fps")
            Spacer(Modifier.weight(1f))
            Text("Onion: ${s.onionMode.name}")
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(4.dp)) {
            s.frames.forEachIndexed { index, frame ->
                val bmp by remember(index, s.frames.size) {
                    mutableStateOf(
                        NativeEngine.render(
                            s.width, s.height, frame, s.layers, emptyList(), 0f,
                            s.backgroundColor(), null,
                        ).let { Bitmap.createScaledBitmap(it, 72, 72, true) }
                    )
                }
                Column(
                    Modifier.padding(2.dp).clip(RoundedCornerShape(6.dp))
                        .background(if (index == s.currentFrame) MaterialTheme.colorScheme.primary else Color.DarkGray)
                        .clickable { s.selectFrame(index); onRefresh() }
                        .padding(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(bmp.asImageBitmap(), "Frame ${index + 1}", Modifier.size(64.dp))
                    Text("${index + 1}", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ExportDialog(onDismiss: () -> Unit, onGif: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export animation") },
        text = { Text("Save your cartoon as an animated GIF.") },
        confirmButton = { TextButton(onClick = { onGif(); onDismiss() }) { Text("Export GIF") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TextDialog(
    value: TextFieldValue,
    onValue: (TextFieldValue) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add text") },
        text = { OutlinedTextField(value = value, onValueChange = onValue, label = { Text("Text") }) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
