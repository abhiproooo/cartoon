# 🎬 Cartoon

**Cartoon** is a free, open-source 2D frame-by-frame animation studio for Android — inspired by the feature set of FlipaClip, built from scratch with **Kotlin + Jetpack Compose** for the interface and **C++ (JNI)** for the heavy lifting.

> 🧪 Builds are compiled in the cloud by GitHub Actions — no local Android SDK required.

## Download

- Latest APK: [GitHub Actions artifacts](https://github.com/abhiproooo/cartoon/actions)
- Landing page: [abhiproooo.github.io/cartoon](https://abhiproooo.github.io/cartoon)

## Features

### Drawing tools
- 🖌️ **Brush** — Ink Pen, Fine Pen, Pencil, Marker, Airbrush, Watercolor
- 🧽 **Eraser**, 🪣 **Color Fill**, **Smudge**, **Blur**
- 🎨 **Eyedropper** — sample any pixel on the canvas
- 🔤 **Text tool** — place text on a frame
- Brush settings: thickness/size, opacity, smudge, blur, stabilizer

### Animation
- 🎞️ **Frame timeline** with thumbnails
- ➕ Add frame before/after, copy, paste, clone last frame, delete
- 🧅 **Onion skin** — previous, next or both frames, tinted and adjustable opacity
- ▶️ Playback with configurable **FPS (1–30)**
- Frame hold/timing per frame

### Layers & colour
- 🗂️ Add / delete / hide / lock / clear layers, per-layer opacity
- 🎨 Curated swatch palette, background colour, background styles: white, black, paper, grid, transparent
- ▦ Grid overlay

### Import / export
- 🎬 Export animation as **animated GIF** (built-in LZW encoder) at chosen FPS
- 🖼️ Export individual PNG frames
- Canvas sizes (720×720 default)

### Engine
C++ (`app/src/main/cpp/native-engine.cpp`) handles stroke rasterisation for every brush family, Porter-Duff blending, flood fill, smudging, blurring, tinting and frame compositing. Kotlin drives the Compose UI and talks to the engine through JNI.

## Build

Pushes to `main` automatically run `.github/workflows/build.yml`, which installs JDK 17, Gradle 8.7, the Android SDK/NDK/CMake, builds debug and release APKs, and uploads them as artifacts.

To build locally (requires Android SDK 36 + NDK 26 + CMake 3.22):
```bash
gradle assembleDebug
```

## Feature catalog (from FlipaClip 5.2.0 APK analysis)

The following features were identified by decompiling/decoding resources from FlipaClip and re-implemented or planned for Cartoon:

| Area | Features |
|---|---|
| Brushes | Brush settings (thickness, opacity, color, blur, smudge, stabilizer), eraser with fade, fill with strength, smudge, blur |
| Tools | Brush, eraser, fill, smudge, blur, eyedropper, text, move, zoom, ruler/square |
| Frames | Add frame before/after, copy, paste before/after, paste into frame, delete, clone last frame, select all frames, frames viewer |
| Onion | Onion skin (previous/next/between all frames, to beginning/end), onion opacity |
| Layers | Add layer, merge, layer settings (opacity, glow, pixel effect), visibility, lock |
| Colour | Wheel, classic, harmony, value, swatch, hex, preset colours |
| Backgrounds | Paper, patterns, scenes, other, transparent, background colour |
| Canvas | Preset and custom canvas sizes |
| Media | Image import, video import, audio recording/audio library, add audio to timeline |
| Text | Add/edit text |
| Export | Make movie (GIF/video), share project, export PNG frame, FPS selection, grid |

## License

Dual-licensed under the [MIT License](LICENSE) and the [Apache License 2.0](LICENSE-APACHE), at your option. Commercial use is permitted. This is an independent implementation; it is not affiliated with or endorsed by FlipaClip / Vblast.
