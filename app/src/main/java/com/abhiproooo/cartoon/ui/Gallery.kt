package com.abhiproooo.cartoon.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhiproooo.cartoon.model.AssetLibrary
import com.abhiproooo.cartoon.model.BackgroundPreset

/** A saved project shown in the gallery. */
data class ProjectCard(
    val name: String,
    val thumbnail: Bitmap?,
    val fps: Int,
    val durationSeconds: Int,
)

/** The Home / Projects gallery — matches Flipaclip's home screen. */
@Composable
fun ProjectsGallery(
    projects: List<ProjectCard>,
    onOpen: (ProjectCard) -> Unit,
    onCreate: () -> Unit,
) {
    var tab by remember { mutableStateOf("Projects") }
    Column(Modifier.fillMaxSize().background(Dark)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {}) { Icon(Icons.Default.Menu, "Menu", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            Text("Cartoon", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(50))
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(
                    listOf(Color(0xFFFF3366), Color(0xFFB026FF)))),
                contentAlignment = Alignment.Center) { Text("💎", fontSize = 18.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            listOf("Projects", "Movies").forEach { t ->
                Text(t, color = if (tab == t) Pink else Color(0xFFAAAAAA),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { tab = t }.padding(end = 20.dp))
            }
            Spacer(Modifier.weight(1f))
            Text("⋯", color = Color.White, fontSize = 22.sp)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(projects.size) { i -> ProjectTile(projects[i], onOpen) }
        }
        Row(Modifier.fillMaxWidth().height(72.dp).background(Darker),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly) {
            HomeNav("▤", "HOME", true) {}
            HomeNav("🚀", "DISCOVER", false) {}
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(50)).background(Pink)
                .clickable(onClick = onCreate), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, "New project", tint = Color.White)
            }
            HomeNav("▦", "WATCH", false) {}
            HomeNav("🔍", "SEARCH", false) {}
        }
    }
}

@Composable
private fun HomeNav(icon: String, label: String, active: Boolean, click: () -> Unit) {
    Column(Modifier.clickable { click() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, color = if (active) Pink else Color(0xFFAAAAAA), fontSize = 20.sp)
        Text(label, color = if (active) Pink else Color(0xFFAAAAAA), fontSize = 10.sp)
    }
}

@Composable
private fun ProjectTile(p: ProjectCard, onOpen: (ProjectCard) -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFEAE8E2)).clickable { onOpen(p) }) {
            p.thumbnail?.let { bmp ->
                Image(bmp.asImageBitmap(), p.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(6.dp)) {
                Text("0:${p.durationSeconds.toString().padStart(2, '0')}", color = Color.White,
                    fontSize = 11.sp, modifier = Modifier.background(Color(0x88000000), RoundedCornerShape(8.dp)).padding(4.dp))
                Spacer(Modifier.width(4.dp))
                Text("${p.fps} fps", color = Color.White, fontSize = 11.sp,
                    modifier = Modifier.background(Color(0x88000000), RoundedCornerShape(8.dp)).padding(4.dp))
            }
        }
        Text(p.name, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Create Project setup screen — name, background, canvas size and FPS. */
@Composable
fun CreateProjectScreen(
    onCreate: (String, BackgroundPreset, Int, Int, Int) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var background by remember { mutableStateOf(BackgroundPreset.WHITE) }
    var size by remember { mutableStateOf(Pair(720, 720)) }
    var fps by remember { mutableStateOf(12) }
    Column(Modifier.fillMaxSize().background(Dark).padding(20.dp)) {
        IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        Text("Project name", color = Pink, fontSize = 15.sp)
        OutlinedTextField(value = name, onValueChange = { name = it },
            label = { Text("Name your animation", color = Color(0xFFBBBBBB)) },
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Text("Choose background", color = Pink, fontSize = 15.sp)
        Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFF7F5F0)), contentAlignment = Alignment.Center) {
            Text("Preview", color = Color(0xFFAAAAAA))
        }
        Row(Modifier.fillMaxWidth().background(Pill, RoundedCornerShape(24.dp)).padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            IconButton(onClick = { background = BackgroundPreset.WHITE }) { Text("▤", color = Color.White) }
            IconButton(onClick = { background = BackgroundPreset.PAPER }) { Text("🎨", color = Color.White) }
            IconButton(onClick = { background = BackgroundPreset.SCENES }) { Icon(Icons.Default.Image, "Image", tint = Color.White) }
            IconButton(onClick = { background = BackgroundPreset.BLACK }) { Text("◉", color = Color.White) }
        }
        Spacer(Modifier.height(20.dp))
        Text("Format", color = Pink, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth()) {
            Text("Choose canvas size", color = Color.White, modifier = Modifier.weight(1f))
            Text("${size.first}×${size.second}", color = Pink, modifier = Modifier.clickable {
                val options = AssetLibrary.canvasSizes
                val i = options.indexOfFirst { it.second == size }
                size = options[(i + 1) % options.size].second
            })
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text("Choose frames per second", color = Color.White, modifier = Modifier.weight(1f))
            Text("$fps FPS", color = Pink, modifier = Modifier.clickable { fps = if (fps >= 40) 1 else fps + 1 })
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = { onCreate(name.ifBlank { "My Cartoon" }, background, size.first, size.second, fps) },
            Modifier.fillMaxWidth().height(56.dp), enabled = true) {
            Text("CREATE PROJECT", color = Color.White)
        }
    }
}
