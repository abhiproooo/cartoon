package com.abhiproooo.cartoon.ui

import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.abhiproooo.cartoon.engine.CartoonState
import com.abhiproooo.cartoon.engine.NativeEngine
import com.abhiproooo.cartoon.export.Exporter
import com.abhiproooo.cartoon.model.AssetLibrary
import com.abhiproooo.cartoon.model.BackgroundPreset
import com.abhiproooo.cartoon.model.ColorMode
import com.abhiproooo.cartoon.model.ExportFormat
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.Tool
import kotlinx.coroutines.delay

/** Enum of the docker panels docked on the right. */
private enum class Docker { BRUSHES, LAYERS, COLOR, ONION, SETTINGS, AUDIO, NONE }

@Composable
fun CartoonApp(state: CartoonState) {
    var docker by remember { mutableStateOf(Docker.BRUSHES) }
    var showExport by remember { mutableStateOf(false) }
    var showCanvasSize by remember { mutableStateOf(false) }
    var showFramesViewer by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textValue by remember { mutableStateOf(TextFieldValue("")) }
    val canvasRef = remember { mutableStateOf<DrawingCanvas?>(null) }
    val clipboard = remember { mutableStateOf<IntArray?>(null) }

    LaunchedEffect(state.playing, state.fps, state.frames.size) {
        if (state.playing) {
            while (state.playing) {
                delay(1000L / state.fps.coerceAtLeast(1))
                state.selectFrame((state.currentFrame + 1) % state.frames.size)
                canvasRef.value?.refresh()
            }
        }
    }

    CartoonTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                TopBar(state, docker, onDocker = { docker = it }, onExport = { showExport = true },
                    onUndo = { state.undo(); canvasRef.value?.refresh() },
                    onRedo = { state.redo(); canvasRef.value?.refresh() })

                Row(Modifier.fillMaxWidth().weight(1f)) {
                    ToolRail(state)
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        AndroidView(
                            factory = { ctx -> DrawingCanvas(ctx).also { v ->
                                v.state = state
                                v.onColorPicked = { state.color = it }
                                v.onTextRequested = { x, y -> showText = x to y }
                                canvasRef.value = v
                            } },
                            update = { v -> v.state = state; v.refresh() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    when (docker) {
                        Docker.BRUSHES -> BrushDocker(state, Modifier.width(224.dp))
                        Docker.LAYERS -> LayersDocker(state, Modifier.width(224.dp))
                        Docker.COLOR -> ColorDocker(state, Modifier.width(224.dp))
                        Docker.ONION -> OnionDocker(state, Modifier.width(224.dp))
                        Docker.SETTINGS -> SettingsDocker(state, Modifier.width(224.dp))
                        Docker.AUDIO -> AudioDocker(state, Modifier.width(224.dp))
                        Docker.NONE -> Unit
                    }
                }

                Timeline(state, onRefresh = { canvasRef.value?.refresh() },
                    clipboard = clipboard,
                    onFramesViewer = { showFramesViewer = true })
            }

            if (showExport) ExportDialog(state, { showExport = false }, canvasRef)
            if (showCanvasSize) CanvasSizeDialog(state, { showCanvasSize = false }) { canvasRef.value?.refresh() }
            if (showFramesViewer) FramesViewer(state, { showFramesViewer = false }) { canvasRef.value?.refresh() }
            showText?.let { (x, y) -> TextDialog(textValue, { textValue = it }, {
                state.addText(textValue.text, x, y, state.brushSize * 6f, state.color)
                showText = null
            }, { showText = null }) }
        }
    }

    LaunchedEffect(state.currentFrame, state.frames.size, state.onionMode, state.background, state.showGrid) {
        canvasRef.value?.refresh()
    }
}

@Composable
private fun TopBar(s: CartoonState, docker: Docker, onDocker: (Docker) -> Unit,
                   onExport: () -> Unit, onUndo: () -> Unit, onRedo: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🎬 Cartoon", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(value = s.projectName, onValueChange = { s.projectName = it },
            modifier = Modifier.width(150.dp).height(48.dp), singleLine = true)
        IconButton(onClick = onUndo) { Icon(Icons.Default.Undo, "Undo") }
        IconButton(onClick = onRedo) { Icon(Icons.Default.Redo, "Redo") }
        IconButton(onClick = { s.onionMode = when (s.onionMode) {
            OnionMode.OFF -> OnionMode.PREVIOUS; OnionMode.PREVIOUS -> OnionMode.BOTH
            OnionMode.BOTH -> OnionMode.NEXT; OnionMode.NEXT -> OnionMode.OFF } }) {
            Text("🧅")
        }
        IconButton(onClick = { s.playing = !s.playing }) {
            Icon(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play")
        }
        Spacer(Modifier.weight(1f))
        DockerButton("🖌", Docker.BRUSHES, docker, onDocker)
        DockerButton("🗂", Docker.LAYERS, docker, onDocker)
        DockerButton("🎨", Docker.COLOR, docker, onDocker)
        DockerButton("🧅", Docker.ONION, docker, onDocker)
        DockerButton("⚙", Docker.SETTINGS, docker, onDocker)
        DockerButton("🎵", Docker.AUDIO, docker, onDocker)
        IconButton(onClick = onExport) { Icon(Icons.Default.Movie, "Export") }
    }
}

@Composable
private fun DockerButton(label: String, id: Docker, current: Docker, onDocker: (Docker) -> Unit) {
    Box(Modifier.padding(2.dp).size(40.dp).clip(RoundedCornerShape(8.dp))
            .background(if (current == id) MaterialTheme.colorScheme.primary.copy(0.3f) else Color.Transparent)
            .clickable { onDocker(if (current == id) Docker.NONE else id) },
        contentAlignment = Alignment.Center) { Text(label) }
}

@Composable
private fun ToolRail(s: CartoonState) {
    Column(Modifier.background(MaterialTheme.colorScheme.surface).padding(4.dp)
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ToolButton(Icons.Default.Brush, "Brush", s.tool == Tool.BRUSH) { s.chooseTool(Tool.BRUSH) }
        ToolButton(Icons.Default.Edit, "Eraser", s.tool == Tool.ERASER) { s.chooseTool(Tool.ERASER) }
        ToolButton(Icons.Default.FormatColorFill, "Fill", s.tool == Tool.FILL) { s.chooseTool(Tool.FILL) }
        ToolButton(Icons.Default.Brush, "Smudge", s.tool == Tool.SMUDGE) { s.chooseTool(Tool.SMUDGE) }
        ToolButton(Icons.Default.Brush, "Blur", s.tool == Tool.BLUR) { s.chooseTool(Tool.BLUR) }
        ToolButton(Icons.Default.Palette, "Eyedropper", s.tool == Tool.EYEDROPPER) { s.chooseTool(Tool.EYEDROPPER) }
        ToolButton(Icons.Default.TextFields, "Text", s.tool == Tool.TEXT) { s.chooseTool(Tool.TEXT) }
        ToolButton(Icons.Default.Edit, "Line", s.tool == Tool.SHAPE) { s.chooseTool(Tool.SHAPE) }
        ToolButton(Icons.Default.GridOn, "Move", s.tool == Tool.MOVE) { s.chooseTool(Tool.MOVE) }
        ToolButton(Icons.Default.Add, "Zoom", s.tool == Tool.ZOOM) { s.chooseTool(Tool.ZOOM) }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, active: Boolean, click: () -> Unit) {
    IconButton(onClick = click, modifier = Modifier.clip(RoundedCornerShape(8.dp))
        .background(if (active) MaterialTheme.colorScheme.primary.copy(0.25f) else Color.Transparent)
        .border(1.dp, if (active) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp))) {
        Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DockerShell(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.background(MaterialTheme.colorScheme.surface).padding(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun BrushDocker(s: CartoonState, modifier: Modifier) = DockerShell("Brushes", modifier) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        AssetLibrary.brushes.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(2.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (s.brush.name == b.name) MaterialTheme.colorScheme.primary.copy(0.25f) else Color.Transparent)
                    .clickable { s.chooseBrush(b) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).background(Color(b.name.hashCode() or 0xFF000000.toInt())))
                Spacer(Modifier.width(8.dp)); Text(b.name, style = MaterialTheme.typography.labelMedium)
            }
        }
        SliderLabel("Size", s.brushSize, 1f, 120f) { s.brushSize = it }
        SliderLabel("Opacity", s.opacity, 0f, 1f) { s.opacity = it }
        SliderLabel("Stabilizer", s.stabilizer, 0f, 0.9f) { s.stabilizer = it }
        SliderLabel("Smudge", s.brush.smudge, 0f, 1f) { s.brush = s.brush.copy(smudge = it) }
        SliderLabel("Blur", s.brush.blur, 0f, 1f) { s.brush = s.brush.copy(blur = it) }
        SliderLabel("Fill strength", s.fillStrength, 0f, 1f) { s.fillStrength = it }
        Button(onClick = { s.applyGlow(s.color, s.brushSize, 0.5f) }) { Text("Apply Glow") }
        Button(onClick = { s.applyPixelate(6f) }) { Text("Pixelate") }
        Row {
            Button(onClick = { s.flipCurrent(true) }) { Text("Flip H") }
            Spacer(Modifier.width(4.dp))
            Button(onClick = { s.flipCurrent(false) }) { Text("Flip V") }
        }
    }
}

@Composable
private fun LayersDocker(s: CartoonState, modifier: Modifier) = DockerShell("Layers", modifier) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.addLayer() }) { Icon(Icons.Default.Add, "Add layer") }
            Button(onClick = { s.mergeDown() }) { Text("Merge") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            s.layers.indices.reversed().forEach { i ->
                val l = s.layers[i]
                Row(Modifier.fillMaxWidth().padding(3.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (i == s.currentLayer) MaterialTheme.colorScheme.primary.copy(0.2f) else Color.Transparent)
                        .clickable { s.currentLayer = i }, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { s.toggleVisibility(i) }) {
                        Icon(if (l.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Visibility")
                    }
                    Text(l.name, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                    IconButton(onClick = { s.toggleLock(i) }) { Text(if (l.locked) "🔒" else "🔓") }
                    IconButton(onClick = { s.deleteLayer(i) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
        SliderLabel("Opacity", s.layers.getOrNull(s.currentLayer)?.opacity ?: 1f, 0f, 1f) {
            s.setLayerOpacity(s.currentLayer, it)
        }
        Button(onClick = { s.clearLayer() }) { Text("Clear layer") }
    }
}

@Composable
private fun ColorDocker(s: CartoonState, modifier: Modifier) = DockerShell("Color", modifier) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(8.dp))
                .background(Color(s.color)).border(2.dp, Color.White))
        Spacer(Modifier.height(8.dp))
        Text("Mode: ${s.colorMode.name}", style = MaterialTheme.typography.labelSmall)
        Row { ColorMode.entries.forEach { m -> Button(onClick = { s.colorMode = m }, Modifier.padding(2.dp)) { Text(m.name.take(3)) } } }
        Spacer(Modifier.height(8.dp))
        AssetLibrary.swatches.chunked(4).forEach { row ->
            Row { row.forEach { c -> Box(Modifier.padding(3.dp).size(38.dp).clip(RoundedCornerShape(8.dp))
                .background(Color(c)).border(2.dp, if (s.color == c) MaterialTheme.colorScheme.primary else Color.DarkGray)
                .clickable { s.color = c }) } }
        }
        Spacer(Modifier.height(8.dp))
        Text("Background", style = MaterialTheme.typography.labelMedium)
        Row { BackgroundPreset.entries.forEach { b -> Button(onClick = { s.background = b }, Modifier.padding(2.dp)) { Text(b.name.take(4)) } } }
        OutlinedTextField(value = "hex", onValueChange = {}, enabled = false, label = { Text("HEX support") })
    }
}

@Composable
private fun OnionDocker(s: CartoonState, modifier: Modifier) = DockerShell("Onion skin", modifier) {
    Column {
        Text("Mode: ${s.onionMode.name}")
        Row { OnionMode.entries.forEach { m -> Button(onClick = { s.onionMode = m }, Modifier.padding(2.dp)) { Text(m.name.take(4)) } } }
        SliderLabel("Opacity", s.onionOpacity, 0f, 1f) { s.onionOpacity = it }
        SliderLabel("Previous frames", s.onionPrevCount.toFloat(), 0f, 5f) { s.onionPrevCount = it.toInt() }
        SliderLabel("Next frames", s.onionNextCount.toFloat(), 0f, 5f) { s.onionNextCount = it.toInt() }
        Box(Modifier.fillMaxWidth().height(32.dp).background(Color(s.onionTintPrev)).clickable { /* tint pick */ })
        Box(Modifier.fillMaxWidth().height(32.dp).background(Color(s.onionTintNext)).clickable { /* tint pick */ })
    }
}

@Composable
private fun SettingsDocker(s: CartoonState, modifier: Modifier) = DockerShell("Settings", modifier) {
    var showSize by remember { mutableStateOf(false) }
    if (showSize) CanvasSizeDialog(s, { showSize = false }) { /* canvas redraws via state */ }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SliderLabel("FPS", s.fps.toFloat(), 1f, 30f) { s.fps = it.toInt() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Grid"); Switch(s.showGrid, { s.showGrid = it })
        }
        SliderLabel("Grid opacity", s.gridOpacity, 0f, 1f) { s.gridOpacity = it }
        SliderLabel("Zoom", s.zoom, 0.5f, 4f) { s.zoom = it }
        Button(onClick = { s.panX = 0f; s.panY = 0f; s.zoom = 1f }) { Text("Reset view") }
        Text("Canvas: ${s.width} × ${s.height}", style = MaterialTheme.typography.labelSmall)
        Button(onClick = { showSize = true }) { Text("Change canvas size") }
        Row {
            AssetLibrary.canvasSizes.take(3).forEach { (name, size) ->
                Button(onClick = { s.scaleCanvas(size.first, size.second) }, Modifier.padding(2.dp)) { Text(name) }
            }
        }
    }
}

@Composable
private fun AudioDocker(s: CartoonState, modifier: Modifier) = DockerShell("Audio", modifier) {
    Column {
        Button(onClick = { s.addAudio("Recording ${s.audioTracks.size + 1}", s.currentFrame, 12) }) { Text("+ Audio track") }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            s.audioTracks.forEach { t ->
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🎵 ${t.name} @ frame ${t.startFrame + 1}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                    IconButton(onClick = { s.removeAudio(t.id) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
    }
}

@Composable
private fun Switch(checked: Boolean, change: (Boolean) -> Unit) {
    androidx.compose.material3.Switch(checked = checked, onCheckedChange = change)
}

@Composable
private fun SliderLabel(label: String, value: Float, from: Float, to: Float, change: (Float) -> Unit) {
    Text("$label: ${"%.2f".format(value)}", style = MaterialTheme.typography.labelSmall)
    Slider(value = value.coerceIn(from, to), onValueChange = change, valueRange = from..to)
}

@Composable
private fun Timeline(s: CartoonState, onRefresh: () -> Unit,
                     clipboard: androidx.compose.runtime.MutableState<IntArray?>, onFramesViewer: () -> Unit) {
    Column(Modifier.fillMaxWidth().height(160.dp).background(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.addFrame(true); onRefresh() }) { Icon(Icons.Default.Add, "Add frame") }
            IconButton(onClick = { clipboard.value = s.copyFrame() }) { Icon(Icons.Default.ContentCopy, "Copy") }
            IconButton(onClick = { clipboard.value?.let { s.pasteFrame(pixels = it); onRefresh() } }) { Text("📋") }
            IconButton(onClick = { s.cloneLastFrame(); onRefresh() }) { Text("⧉") }
            IconButton(onClick = { s.deleteFrame(); onRefresh() }) { Icon(Icons.Default.Delete, "Delete") }
            IconButton(onClick = { s.playing = !s.playing }) {
                Icon(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play")
            }
            Text("${s.currentFrame + 1}/${s.frames.size} · ${s.fps}fps")
            Spacer(Modifier.weight(1f))
            Button(onClick = onFramesViewer) { Text("Frames") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(4.dp)) {
            s.frames.forEachIndexed { i, f ->
                val bmp: ImageBitmap by remember(i, s.frames.size) {
                    mutableStateOf(NativeEngine.frameBitmap(s.width, s.height, f, s.layers, s.backgroundArgb())
                        .let { Bitmap.createScaledBitmap(it, 72, 72, true) }.asImageBitmap())
                }
                Column(Modifier.padding(2.dp).clip(RoundedCornerShape(6.dp))
                        .background(if (i == s.currentFrame) MaterialTheme.colorScheme.primary else Color.DarkGray)
                        .clickable { s.selectFrame(i); onRefresh() }.padding(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(bmp, "Frame ${i + 1}", Modifier.size(60.dp))
                    Text("${i + 1} · ${f.hold}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ExportDialog(s: CartoonState, dismiss: () -> Unit, canvasRef: androidx.compose.runtime.MutableState<DrawingCanvas?>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var format by remember { mutableStateOf(s.exportFormat) }
    val mime = when (format) {
        ExportFormat.GIF -> "image/gif"
        ExportFormat.MP4 -> "video/mp4"
        ExportFormat.PNG_SEQUENCE -> "application/zip"
        ExportFormat.SPRITE_SHEET -> "image/png"
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        uri?.let { out ->
            val frames = s.frames.map { NativeEngine.frameBitmap(s.width, s.height, it, s.layers, s.backgroundArgb()) }
            when (format) {
                ExportFormat.GIF -> context.contentResolver.openOutputStream(out)?.use {
                    it.write(Exporter.exportGif(frames, 100 / s.fps.coerceAtLeast(1)))
                }
                ExportFormat.PNG_SEQUENCE -> context.contentResolver.openOutputStream(out)?.use {
                    Exporter.exportPngSequence(frames, it)
                }
                ExportFormat.SPRITE_SHEET -> context.contentResolver.openOutputStream(out)?.use {
                    Exporter.exportSpriteSheet(frames, 4).compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                ExportFormat.MP4 -> {
                    val tmp = java.io.File(context.cacheDir, "cartoon.mp4")
                    Exporter.exportMp4(frames, s.fps, tmp.absolutePath)
                    context.contentResolver.openOutputStream(out)?.use { dst -> tmp.inputStream().use { it.copyTo(dst) } }
                }
            }
        }
        dismiss()
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Make Movie") },
        text = {
            Column {
                Row { ExportFormat.entries.forEach { f ->
                    Button(onClick = { format = f }, Modifier.padding(2.dp)) { Text(f.name.replace('_', ' ')) }
                } }
            }
        },
        confirmButton = { TextButton(onClick = { launcher.launch("${s.projectName}.${format.name.lowercase()}") }) { Text("Export") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun CanvasSizeDialog(s: CartoonState, dismiss: () -> Unit, refresh: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Canvas size") },
        text = { Column {
            AssetLibrary.canvasSizes.forEach { (n, sz) ->
                Button(onClick = { s.scaleCanvas(sz.first, sz.second); refresh(); dismiss() }, Modifier.fillMaxWidth()) { Text("$n ${sz.first}×${sz.second}") }
            }
        } }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable
private fun FramesViewer(s: CartoonState, dismiss: () -> Unit, refresh: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Frames viewer") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            s.frames.forEachIndexed { i, f ->
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Frame ${i + 1}", Modifier.weight(1f))
                    Text("Hold: ${f.hold}")
                    Button(onClick = { s.setFrameHold(i, f.hold + 1) }) { Text("+") }
                    Button(onClick = { s.setFrameHold(i, f.hold - 1) }) { Text("-") }
                    IconButton(onClick = { s.selectFrame(i); refresh() }) { Icon(Icons.Default.Edit, "Go") }
                }
            }
        } }, confirmButton = { TextButton(onClick = dismiss) { Text("Done") } })
}

@Composable
private fun TextDialog(value: TextFieldValue, onValue: (TextFieldValue) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add text") },
        text = { OutlinedTextField(value = value, onValueChange = onValue, label = { Text("Text") }) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
