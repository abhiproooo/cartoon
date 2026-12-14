package com.abhiproooo.cartoon.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val Pink = Color(0xFFFF3366)
private val Dark = Color(0xFF2B2B2D)
private val Darker = Color(0xFF232325)
private val Pill = Color(0xFF1E1E20)

@Composable
fun CartoonApp(state: CartoonState) {
    var mode by remember { mutableStateOf("Classic") }
    var panelHeight by remember { mutableFloatStateOf(220f) }
    var showExport by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textValue by remember { mutableStateOf(TextFieldValue("")) }
    var showBrushSheet by remember { mutableStateOf(true) }
    val canvasRef = remember { mutableStateOf<GLCanvasView?>(null) }
    val clipboard = remember { mutableStateOf<IntArray?>(null) }

    LaunchedEffect(state.playing, state.fps, state.frames.size) {
        if (state.playing) while (state.playing) {
            delay(1000L / state.fps.coerceAtLeast(1))
            state.selectFrame((state.currentFrame + 1) % state.frames.size)
            canvasRef.value?.refresh()
        }
    }

    CartoonTheme {
        Surface(Modifier.fillMaxSize(), color = Dark) {
            Column(Modifier.fillMaxSize()) {
                FlipTopBar(state, mode, { mode = it }, onMenu = { showSettings = true })

                // horizontal tool pill
                ToolPill(state, showBrushSheet) { showBrushSheet = it }

                // canvas area
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        factory = { ctx -> GLCanvasView(ctx).also { v ->
                            v.state = state
                            v.onColorPicked = { state.color = it }
                            v.onTextRequested = { x, y -> showText = x to y }
                            canvasRef.value = v
                        } },
                        update = { v -> v.state = state; v.computeTransformPublic(); v.refresh() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                PlaybackBar(state)

                // draggable lower panel
                TimelinePanel(state, panelHeight, { panelHeight = it }, clipboard, canvasRef)

                BottomActionBar(state, clipboard, canvasRef, onImageVideo = { /* import */ }, onAddAudio = {
                    state.addAudio("Recording ${state.audioTracks.size + 1}", state.currentFrame, 12)
                })
            }

            if (showBrushSheet && state.tool in listOf(Tool.BRUSH, Tool.ERASER, Tool.FILL, Tool.SMUDGE, Tool.BLUR)) {
                BrushSheet(state, onDismiss = { showBrushSheet = false })
            }
            if (showExport) ExportDialog(state, { showExport = false })
            if (showSettings) SettingsDialog(state, { showSettings = false }, { showExport = true }) { canvasRef.value?.refresh() }
            showText?.let { (x, y) -> TextDialog(textValue, { textValue = it }, {
                state.addText(textValue.text, x, y, state.brushSize * 6f, state.color); showText = null
            }, { showText = null }) }
        }
    }

    LaunchedEffect(state.currentFrame, state.frames.size, state.onionMode, state.background, state.showGrid) {
        canvasRef.value?.refresh()
    }
}

@Composable
private fun FlipTopBar(s: CartoonState, mode: String, onMode: (String) -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).background(Darker).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {}) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        Text("💎", fontSize = 26.sp, color = Pink)
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (mode == "Classic") "▣◊▣" else "▤", color = Color.White, fontSize = 18.sp)
            Text(mode, color = Color.White, fontSize = 13.sp,
                modifier = Modifier.clickable { onMode(if (mode == "Classic") "Studio" else "Classic") })
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = {}) { Icon(Icons.Default.Share, "Share", tint = Pink) }
        IconButton(onClick = onMenu) { Icon(Icons.Default.MoreVert, "More", tint = Color.White) }
    }
}

@Composable
private fun ToolPill(s: CartoonState, showBrush: Boolean, onBrush: (Boolean) -> Unit) {
    val tools = listOf(
        Tool.BRUSH to Icons.Default.Brush, Tool.MOVE to Icons.Default.Edit,
        Tool.ERASER to Icons.Default.Edit, Tool.SHAPE to Icons.Default.FormatColorFill,
        Tool.FILL to Icons.Default.FormatColorFill, Tool.TEXT to Icons.Default.TextFields,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .background(Pill, RoundedCornerShape(28.dp)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = { onBrush(!showBrush) }) { Text("⋮", color = Color.White, fontSize = 20.sp) }
        tools.forEach { (tool, icon) ->
            val active = s.tool == tool
            IconButton(onClick = {
                if (tool == Tool.BRUSH) onBrush(true) else { s.chooseTool(tool); onBrush(false) }
            }, modifier = Modifier.clip(RoundedCornerShape(18.dp))
                .background(if (active) Pink else Color.Transparent)) {
                Icon(icon, tool.label, tint = if (active) Color.White else Color(0xFFDDDDDD))
            }
        }
    }
}

@Composable
private fun PlaybackBar(s: CartoonState) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Row(Modifier.background(Pill, RoundedCornerShape(24.dp)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { s.selectFrame(0) }) { Icon(Icons.Default.SkipPrevious, "Start", tint = Color.White) }
            IconButton(onClick = { s.playing = !s.playing }) {
                Icon(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play", tint = Color.White)
            }
            IconButton(onClick = { s.selectFrame(s.frames.lastIndex) }) { Icon(Icons.Default.SkipNext, "End", tint = Color.White) }
            val sec = (s.currentFrame.toFloat() / s.fps)
            Text("00:%02d.%02d".format(sec.toInt(), ((sec - sec.toInt()) * 100).toInt()),
                color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun TimelinePanel(s: CartoonState, height: Float, onHeight: (Float) -> Unit,
                          clipboard: androidx.compose.runtime.MutableState<IntArray?>,
                          canvasRef: androidx.compose.runtime.MutableState<GLCanvasView?>) {
    Column(Modifier.fillMaxWidth().height(height.dp).background(Darker)) {
        // drag handle
        Box(Modifier.fillMaxWidth().height(20.dp).pointerInput(Unit) {
            detectDragGestures { change, drag ->
                change.consume()
                onHeight((height - drag.y / 2f).coerceIn(90f, 520f))
            }
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(48.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF777777)))
        }

        Row(Modifier.fillMaxWidth().height(36.dp)) {
            Box(Modifier.width(88.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = { s.addFrame(true); canvasRef.value?.refresh() }) { Icon(Icons.Default.Add, "Add frame", tint = Color.White) }
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                s.frames.forEachIndexed { i, f ->
                    val bmp: ImageBitmap by remember(i, s.frames.size) {
                        mutableStateOf(NativeEngine.frameBitmap(s.width, s.height, f, s.layers, s.backgroundArgb())
                            .let { Bitmap.createScaledBitmap(it, 96, 72, true) }.asImageBitmap())
                    }
                    Box(Modifier.padding(2.dp).size(96.dp, 66.dp).clip(RoundedCornerShape(10.dp))
                            .border(2.dp, if (i == s.currentFrame) Pink else Color.Transparent)
                            .background(Dark).clickable { s.selectFrame(i); canvasRef.value?.refresh() }) {
                        Image(bmp, "Frame ${i + 1}", Modifier.fillMaxSize())
                        Text("${i + 1}", color = if (i == s.currentFrame) Pink else Color.White,
                            fontSize = 12.sp, modifier = Modifier.align(Alignment.TopStart).padding(4.dp))
                    }
                }
            }
        }

        // layer + audio tracks with playhead
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.width(88.dp).verticalScroll(rememberScrollState())) {
                TrackHeader("Layer", onClick = { s.addLayer() })
                TrackHeader("Audio", onClick = { s.addAudio("Track ${s.audioTracks.size + 1}", s.currentFrame, 12) })
            }
            Box(Modifier.weight(1f).background(Dark)) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    repeat(maxOf(s.frames.size, 6)) { i ->
                        val cellColor = if (i < s.frames.size && i == s.currentFrame) Color(0x33FF3366) else Color(0xFF222224)
                        Box(Modifier.size(96.dp, 58.dp).padding(2.dp).clip(RoundedCornerShape(10.dp))
                                .background(cellColor)
                                .clickable { if (i < s.frames.size) s.selectFrame(i) })
                    }
                }
                // playhead
                Box(Modifier.offset(x = (s.currentFrame * 96).dp).width(2.dp).fillMaxHeight().background(Pink))
            }
        }
    }
}

@Composable
private fun TrackHeader(label: String, onClick: () -> Unit) {
    Box(Modifier.padding(4.dp).size(80.dp, 54.dp).clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFEAEAEA)).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Text(label, color = Color(0xFF222222), fontSize = 15.sp)
    }
}

@Composable
private fun BottomActionBar(s: CartoonState, clipboard: androidx.compose.runtime.MutableState<IntArray?>,
                            canvasRef: androidx.compose.runtime.MutableState<GLCanvasView?>,
                            onImageVideo: () -> Unit, onAddAudio: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).background(Darker).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
        Action(Icons.Default.Undo, "Undo") { s.undo(); canvasRef.value?.refresh() }
        Action(Icons.Default.Redo, "Redo") { s.redo(); canvasRef.value?.refresh() }
        Action(Icons.Default.ContentCopy, "Copy") { clipboard.value = s.copyFrame() }
        Action(Icons.Default.ContentCopy, "Paste") { clipboard.value?.let { s.pasteFrame(pixels = it); canvasRef.value?.refresh() } }
        Action(Icons.Default.Image, "Image/Video", onImageVideo)
        Action(Icons.Default.Edit, "Add audio", onAddAudio)
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, click: () -> Unit) {
    Column(Modifier.clickable { click() }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = Color(0xFFAAAAAA), modifier = Modifier.size(22.dp))
        Text(label, color = Color(0xFFAAAAAA), fontSize = 10.sp)
    }
}

@Composable
private fun BrushSheet(s: CartoonState, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Brushes", color = Pink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AssetLibrary.brushes.forEach { b ->
                    Row(Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (s.brush.name == b.name) Color(0x33FF3366) else Color.Transparent)
                            .clickable { s.chooseBrush(b) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(16.dp).background(Color(b.name.hashCode() or 0xFF000000.toInt())))
                        Spacer(Modifier.width(8.dp)); Text(b.name, color = Color.White)
                    }
                }
                SliderLabel("Size", s.brushSize, 1f, 120f) { s.brushSize = it }
                SliderLabel("Opacity", s.opacity, 0f, 1f) { s.opacity = it }
                SliderLabel("Stabilizer", s.stabilizer, 0f, 0.9f) { s.stabilizer = it }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Pink) } })
}

@Composable
private fun SliderLabel(label: String, value: Float, from: Float, to: Float, change: (Float) -> Unit) {
    Text("$label: ${"%.2f".format(value)}", color = Color.White, fontSize = 12.sp)
    Slider(value = value.coerceIn(from, to), onValueChange = change, valueRange = from..to)
}

@Composable
private fun SettingsDialog(s: CartoonState, dismiss: () -> Unit, onExport: () -> Unit, refresh: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Settings", color = Pink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Project: ${s.projectName}", color = Color.White)
                OutlinedTextField(value = s.projectName, onValueChange = { s.projectName = it }, label = { Text("Name") })
                Row { BackgroundPreset.entries.forEach { b -> Button(onClick = { s.background = b }, Modifier.padding(2.dp)) { Text(b.name.take(4)) } } }
                Row { OnionMode.entries.forEach { o -> Button(onClick = { s.onionMode = o }, Modifier.padding(2.dp)) { Text(o.name.take(4)) } } }
                SliderLabel("FPS", s.fps.toFloat(), 1f, 30f) { s.fps = it.toInt() }
                SliderLabel("Onion", s.onionOpacity, 0f, 1f) { s.onionOpacity = it }
                AssetLibrary.canvasSizes.take(4).forEach { (n, sz) ->
                    Button(onClick = { s.scaleCanvas(sz.first, sz.second); refresh() }, Modifier.fillMaxWidth()) { Text("$n ${sz.first}×${sz.second}") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onExport(); dismiss() }) { Text("Make Movie", color = Pink) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable
private fun ExportDialog(s: CartoonState, dismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var format by remember { mutableStateOf(s.exportFormat) }
    val mime = when (format) {
        ExportFormat.GIF -> "image/gif"; ExportFormat.MP4 -> "video/mp4"
        ExportFormat.PNG_SEQUENCE -> "application/zip"; ExportFormat.SPRITE_SHEET -> "image/png"
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        uri?.let { out ->
            val frames = s.frames.map { NativeEngine.frameBitmap(s.width, s.height, it, s.layers, s.backgroundArgb()) }
            when (format) {
                ExportFormat.GIF -> context.contentResolver.openOutputStream(out)?.use { it.write(Exporter.exportGif(frames, 100 / s.fps.coerceAtLeast(1))) }
                ExportFormat.PNG_SEQUENCE -> context.contentResolver.openOutputStream(out)?.use { Exporter.exportPngSequence(frames, it) }
                ExportFormat.SPRITE_SHEET -> context.contentResolver.openOutputStream(out)?.use { Exporter.exportSpriteSheet(frames, 4).compress(Bitmap.CompressFormat.PNG, 100, it) }
                ExportFormat.MP4 -> {
                    val tmp = java.io.File(context.cacheDir, "cartoon.mp4")
                    Exporter.exportMp4(frames, s.fps, tmp.absolutePath)
                    context.contentResolver.openOutputStream(out)?.use { dst -> tmp.inputStream().use { it.copyTo(dst) } }
                }
            }
        }
        dismiss()
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Make Movie", color = Pink) },
        text = { Row { ExportFormat.entries.forEach { f -> Button(onClick = { format = f }, Modifier.padding(2.dp)) { Text(f.name.replace('_', ' ')) } } } },
        confirmButton = { TextButton(onClick = { launcher.launch("${s.projectName}.${format.name.lowercase()}") }) { Text("Export") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun TextDialog(value: TextFieldValue, onValue: (TextFieldValue) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add text", color = Pink) },
        text = { OutlinedTextField(value = value, onValueChange = onValue, label = { Text("Text") }) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
