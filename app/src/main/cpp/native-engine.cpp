#include <jni.h>
#include <cstdint>
#include <vector>
#include <cmath>
#include <cstring>
#include <algorithm>
#include <queue>
#include <android/log.h>

#define LOG_TAG "CartoonEngine"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

using Pixel = uint32_t; // ARGB_8888: 0xAARRGGBB

struct Layer {
    int w = 0;
    int h = 0;
    std::vector<Pixel> px;
};

// ---------- pixel helpers ----------

static inline int a_of(Pixel p) { return (p >> 24) & 0xff; }
static inline int r_of(Pixel p) { return (p >> 16) & 0xff; }
static inline int g_of(Pixel p) { return (p >> 8) & 0xff; }
static inline int b_of(Pixel p) { return p & 0xff; }

static inline Pixel make_pixel(int a, int r, int g, int b) {
    a = std::clamp(a, 0, 255);
    r = std::clamp(r, 0, 255);
    g = std::clamp(g, 0, 255);
    b = std::clamp(b, 0, 255);
    return ((uint32_t)a << 24) | ((uint32_t)r << 16) | ((uint32_t)g << 8) | (uint32_t)b;
}

// Porter-Duff "source over". Straight ARGB in/out.
static inline Pixel blend(Pixel dst, Pixel src, float alpha) {
    if (alpha <= 0.0f) return dst;
    float sa = (a_of(src) / 255.0f) * alpha;
    if (sa <= 0.0f) return dst;
    float da = a_of(dst) / 255.0f;
    float oa = sa + da * (1.0f - sa);
    if (oa <= 0.0f) return 0;
    int a = (int)(oa * 255.0f + 0.5f);
    int r = (int)((r_of(src) * sa + r_of(dst) * da * (1.0f - sa)) / oa + 0.5f);
    int g = (int)((g_of(src) * sa + g_of(dst) * da * (1.0f - sa)) / oa + 0.5f);
    int b = (int)((b_of(src) * sa + b_of(dst) * da * (1.0f - sa)) / oa + 0.5f);
    return make_pixel(a, r, g, b);
}

static inline float hash_noise(int x, int y, int seed) {
    uint32_t h = (uint32_t)(x * 374761393 + y * 668265263 + seed * 1442695041);
    h = (h ^ (h >> 13)) * 1274126177u;
    h = h ^ (h >> 16);
    return (float)(h & 0xffff) / 65535.0f;
}

enum BrushType {
    BRUSH_PEN = 0,
    BRUSH_PENCIL = 1,
    BRUSH_MARKER = 2,
    BRUSH_AIRBRUSH = 3,
    BRUSH_WATERCOLOR = 4,
    BRUSH_ERASER = 5,
    BRUSH_SMUDGE = 6,
    BRUSH_BLUR = 7,
};

static Layer* layer_from(jlong handle) { return reinterpret_cast<Layer*>(handle); }

// Draw one round dab at (cx, cy).
static void dab(Layer* L, float cx, float cy, float radius, Pixel color,
                int brush, float opacity, float smudge, float blur, int seed) {
    if (radius < 0.5f) radius = 0.5f;
    int x0 = (int)std::floor(cx - radius - 1);
    int x1 = (int)std::ceil(cx + radius + 1);
    int y0 = (int)std::floor(cy - radius - 1);
    int y1 = (int)std::ceil(cy + radius + 1);
    x0 = std::max(x0, 0); y0 = std::max(y0, 0);
    x1 = std::min(x1, L->w - 1); y1 = std::min(y1, L->h - 1);

    for (int y = y0; y <= y1; ++y) {
        for (int x = x0; x <= x1; ++x) {
            float dx = x - cx, dy = y - cy;
            float dist = std::sqrt(dx * dx + dy * dy);
            if (dist > radius + 1.0f) continue;
            float falloff = 0.0f;

            switch (brush) {
                case BRUSH_PEN: {
                    // hard edge with 1px anti-alias
                    falloff = dist <= radius - 1.0f ? 1.0f : (radius + 0.5f - dist);
                    break;
                }
                case BRUSH_PENCIL: {
                    if (dist > radius) continue;
                    float grain = hash_noise(x, y, seed);
                    falloff = (dist <= radius - 1.5f ? 1.0f : radius - dist) * (0.45f + 0.55f * grain);
                    break;
                }
                case BRUSH_MARKER: {
                    float d = std::max(std::abs(dx), std::abs(dy)); // square flat tip
                    falloff = d <= radius - 1.0f ? 1.0f : (radius + 0.5f - d);
                    break;
                }
                case BRUSH_AIRBRUSH: {
                    float t = dist / radius;
                    falloff = std::exp(-4.0f * t * t) * 0.22f;
                    if (hash_noise(x, y, seed + 7) > 0.75f) falloff *= 0.4f;
                    break;
                }
                case BRUSH_WATERCOLOR: {
                    float t = dist / radius;
                    float edge = 0.5f + 0.5f * t; // edge darkening
                    falloff = (1.0f - t * t) * edge * 0.55f;
                    falloff *= 0.85f + 0.3f * hash_noise(x, y, seed + 3);
                    break;
                }
                case BRUSH_ERASER: {
                    falloff = dist <= radius - 1.0f ? 1.0f : (radius + 0.5f - dist);
                    break;
                }
                case BRUSH_SMUDGE:
                case BRUSH_BLUR: {
                    falloff = dist <= radius - 1.0f ? 1.0f : (radius + 0.5f - dist);
                    break;
                }
                default:
                    falloff = dist <= radius ? 1.0f : 0.0f;
            }
            falloff = std::clamp(falloff, 0.0f, 1.0f);
            if (falloff <= 0.0f) continue;
            float alpha = falloff * opacity;
            if (alpha <= 0.001f) continue;

            Pixel dst = L->px[y * L->w + x];
            Pixel result;

            if (brush == BRUSH_ERASER) {
                int na = (int)(a_of(dst) * (1.0f - alpha) + 0.5f);
                result = make_pixel(na, r_of(dst), g_of(dst), b_of(dst));
            } else if (brush == BRUSH_SMUDGE) {
                // Pull the underlying colour toward the dab centre colour.
                Pixel src = L->px[(int)std::clamp(cy, 0.f, (float)(L->h - 1)) * L->w +
                                  (int)std::clamp(cx, 0.f, (float)(L->w - 1))];
                float k = alpha * smudge;
                int r = (int)(r_of(dst) + (r_of(src) - r_of(dst)) * k + 0.5f);
                int g = (int)(g_of(dst) + (g_of(src) - g_of(dst)) * k + 0.5f);
                int b = (int)(b_of(dst) + (b_of(src) - b_of(dst)) * k + 0.5f);
                int a = (int)(a_of(dst) + (a_of(src) - a_of(dst)) * k + 0.5f);
                result = make_pixel(a, r, g, b);
            } else if (brush == BRUSH_BLUR) {
                // Box blur of a 5x5 neighbourhood, mixed in by alpha*blur.
                long sr = 0, sg = 0, sb = 0, sa = 0; int n = 0;
                for (int yy = y - 2; yy <= y + 2; ++yy) {
                    for (int xx = x - 2; xx <= x + 2; ++xx) {
                        if (xx < 0 || yy < 0 || xx >= L->w || yy >= L->h) continue;
                        Pixel p = L->px[yy * L->w + xx];
                        sr += r_of(p); sg += g_of(p); sb += b_of(p); sa += a_of(p); n++;
                    }
                }
                if (n > 0) {
                    float k = alpha * blur;
                    int r = (int)(r_of(dst) + ((float)sr / n - r_of(dst)) * k + 0.5f);
                    int g = (int)(g_of(dst) + ((float)sg / n - g_of(dst)) * k + 0.5f);
                    int b = (int)(b_of(dst) + ((float)sb / n - b_of(dst)) * k + 0.5f);
                    int a = (int)(a_of(dst) + ((float)sa / n - a_of(dst)) * k + 0.5f);
                    result = make_pixel(a, r, g, b);
                } else {
                    result = dst;
                }
            } else {
                result = blend(dst, color, alpha);
            }
            L->px[y * L->w + x] = result;
        }
    }
}

extern "C" {

JNIEXPORT jlong JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeCreateLayer(
        JNIEnv*, jclass, jint w, jint h) {
    if (w <= 0 || h <= 0) return 0;
    Layer* L = new Layer();
    L->w = w; L->h = h;
    L->px.assign((size_t)w * h, 0u);
    return reinterpret_cast<jlong>(L);
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeDestroyLayer(
        JNIEnv*, jclass, jlong handle) {
    delete layer_from(handle);
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeClearLayer(
        JNIEnv*, jclass, jlong handle) {
    Layer* L = layer_from(handle);
    if (L) std::fill(L->px.begin(), L->px.end(), 0u);
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeStroke(
        JNIEnv* env, jclass, jlong handle, jfloatArray jpoints, jint color,
        jfloat size, jint brush, jfloat opacity, jfloat smudge, jfloat blur, jfloat stabilizer) {
    Layer* L = layer_from(handle);
    if (!L) return;
    jsize n = env->GetArrayLength(jpoints);
    if (n < 2) return;
    std::vector<float> pts(n);
    env->GetFloatArrayRegion(jpoints, 0, n, pts.data());

    float radius = std::max(0.5f, size / 2.0f);
    int step = std::max(1, (int)(radius * 0.35f));
    static int seedCounter = 1;
    int seed = seedCounter++;

    float px = pts[0], py = pts[1];
    // stabilizer: ease the first point
    for (jsize i = 1; i < n; i += 2) {
        float nx = pts[i], ny = pts[i + 1];
        if (stabilizer > 0.f) {
            nx = px + (nx - px) * (1.0f - std::clamp(stabilizer, 0.f, 0.95f));
            ny = py + (ny - py) * (1.0f - std::clamp(stabilizer, 0.f, 0.95f));
        }
        float dx = nx - px, dy = ny - py;
        float dist = std::sqrt(dx * dx + dy * dy);
        int count = std::max(1, (int)std::ceil(dist / step));
        for (int s = 1; s <= count; ++s) {
            float t = (float)s / count;
            float x = px + dx * t;
            float y = py + dy * t;
            dab(L, x, y, radius, (Pixel)color, brush, opacity, smudge, blur, seed);
        }
        px = nx; py = ny;
    }
    LOGD("stroke: %d points, brush=%d size=%.1f", n / 2, brush, size);
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeFloodFill(
        JNIEnv*, jclass, jlong handle, jint sx, jint sy, jint color, jfloat strength, jint tolerance) {
    Layer* L = layer_from(handle);
    if (!L || sx < 0 || sy < 0 || sx >= L->w || sy >= L->h) return;
    Pixel target = L->px[sy * L->w + sx];
    int tolerance2 = tolerance * tolerance;
    auto colorDist = [&](Pixel p) {
        int dr = r_of(p) - r_of(target);
        int dg = g_of(p) - g_of(target);
        int db = b_of(p) - b_of(target);
        int da = a_of(p) - a_of(target);
        return dr * dr + dg * dg + db * db + da * da;
    };
    if (colorDist((Pixel)color) == 0 && strength >= 1.f) return;

    std::queue<std::pair<int, int>> q;
    std::vector<char> visited((size_t)L->w * L->h, 0);
    q.push({sx, sy});
    visited[sy * L->w + sx] = 1;
    int guard = 0;
    const int MAX = L->w * L->h;
    while (!q.empty() && guard++ < MAX) {
        auto [x, y] = q.front(); q.pop();
        Pixel cur = L->px[y * L->w + x];
        if (colorDist(cur) > tolerance2) continue;
        L->px[y * L->w + x] = blend(cur, (Pixel)color, strength);
        auto push = [&](int nx, int ny) {
            if (nx >= 0 && ny >= 0 && nx < L->w && ny < L->h) {
                size_t idx = (size_t)ny * L->w + nx;
                if (!visited[idx] && colorDist(L->px[idx]) <= tolerance2) {
                    visited[idx] = 1;
                    q.push({nx, ny});
                }
            }
        };
        push(x + 1, y); push(x - 1, y); push(x, y + 1); push(x, y - 1);
    }
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeGetPixels(
        JNIEnv* env, jclass, jlong handle, jintArray out) {
    Layer* L = layer_from(handle);
    if (!L) return;
    env->SetIntArrayRegion(out, 0, (jsize)L->px.size(), reinterpret_cast<const jint*>(L->px.data()));
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeSetPixels(
        JNIEnv* env, jclass, jlong handle, jintArray in) {
    Layer* L = layer_from(handle);
    if (!L) return;
    env->GetIntArrayRegion(in, 0, (jsize)L->px.size(), reinterpret_cast<jint*>(L->px.data()));
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeTint(
        JNIEnv*, jclass, jlong handle, jint color, jfloat amount) {
    Layer* L = layer_from(handle);
    if (!L) return;
    for (size_t i = 0; i < L->px.size(); ++i) {
        Pixel p = L->px[i];
        if (a_of(p) == 0) continue;
        L->px[i] = blend(p, (Pixel)color, amount);
    }
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeComposite(
        JNIEnv* env, jclass, jlongArray jhandles, jfloatArray jopacities,
        jintArray jout, jint bgColor) {
    jsize n = env->GetArrayLength(jhandles);
    jsize m = env->GetArrayLength(jopacities);
    jsize outLen = env->GetArrayLength(jout);
    std::vector<jlong> handles(n);
    std::vector<jfloat> ops(m);
    env->GetLongArrayRegion(jhandles, 0, n, handles.data());
    env->GetFloatArrayRegion(jopacities, 0, m, ops.data());
    std::vector<jint> out((size_t)outLen, (jint)bgColor);
    if (n > 0) {
        Layer* first = layer_from(handles[0]);
        if (first) {
            std::fill(out.begin(), out.end(), (jint)bgColor);
            for (jsize li = 0; li < n; ++li) {
                Layer* L = layer_from(handles[li]);
                if (!L) continue;
                size_t count = std::min((size_t)outLen, L->px.size());
                float op = li < m ? ops[li] : 1.0f;
                for (size_t i = 0; i < count; ++i) {
                    out[i] = (jint)blend((Pixel)out[i], L->px[i], op);
                }
            }
        }
    }
    env->SetIntArrayRegion(jout, 0, outLen, out.data());
}

JNIEXPORT jint JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeWidth(
        JNIEnv*, jclass, jlong handle) {
    Layer* L = layer_from(handle);
    return L ? L->w : 0;
}

JNIEXPORT jint JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeHeight(
        JNIEnv*, jclass, jlong handle) {
    Layer* L = layer_from(handle);
    return L ? L->h : 0;
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeMergeDown(
        JNIEnv*, jclass, jlong dstHandle, jlong srcHandle, jfloat opacity) {
    Layer* dst = layer_from(dstHandle);
    Layer* src = layer_from(srcHandle);
    if (!dst || !src) return;
    size_t n = std::min(dst->px.size(), src->px.size());
    for (size_t i = 0; i < n; ++i) {
        dst->px[i] = blend(dst->px[i], src->px[i], opacity);
    }
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeGlow(
        JNIEnv*, jclass, jlong handle, jint color, jfloat size, jfloat hardness, jfloat alpha) {
    Layer* L = layer_from(handle);
    if (!L || size <= 0.f) return;
    std::vector<Pixel> src = L->px;
    int r = (int)std::ceil(size);
    for (int y = 0; y < L->h; ++y) {
        for (int x = 0; x < L->w; ++x) {
            Pixel p = src[y * L->w + x];
            if (a_of(p) == 0) continue;
            for (int yy = std::max(0, y - r); yy <= std::min(L->h - 1, y + r); ++yy) {
                for (int xx = std::max(0, x - r); xx <= std::min(L->w - 1, x + r); ++xx) {
                    float d = std::sqrt((float)(xx - x) * (xx - x) + (float)(yy - y) * (yy - y));
                    if (d > size) continue;
                    float f = std::pow(1.0f - d / size, 1.0f + hardness * 4.0f);
                    L->px[yy * L->w + xx] = blend(L->px[yy * L->w + xx], (Pixel)color, f * alpha * 0.35f);
                }
            }
        }
    }
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativePixelate(
        JNIEnv*, jclass, jlong handle, jfloat size) {
    Layer* L = layer_from(handle);
    if (!L || size < 1.f) return;
    int s = (int)size;
    std::vector<Pixel> src = L->px;
    for (int y = 0; y < L->h; y += s) {
        for (int x = 0; x < L->w; x += s) {
            Pixel c = src[y * L->w + x];
            for (int yy = y; yy < std::min(L->h, y + s); ++yy)
                for (int xx = x; xx < std::min(L->w, x + s); ++xx)
                    L->px[yy * L->w + xx] = c;
        }
    }
}

JNIEXPORT jlong JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeScaled(
        JNIEnv*, jclass, jlong handle, jint nw, jint nh) {
    Layer* L = layer_from(handle);
    if (!L || nw <= 0 || nh <= 0) return 0;
    Layer* out = new Layer();
    out->w = nw; out->h = nh;
    out->px.assign((size_t)nw * nh, 0u);
    float sx = (float)L->w / nw, sy = (float)L->h / nh;
    for (int y = 0; y < nh; ++y) {
        for (int x = 0; x < nw; ++x) {
            int ox = std::min(L->w - 1, (int)(x * sx));
            int oy = std::min(L->h - 1, (int)(y * sy));
            out->px[y * nw + x] = L->px[oy * L->w + ox];
        }
    }
    return reinterpret_cast<jlong>(out);
}

JNIEXPORT void JNICALL Java_com_abhiproooo_cartoon_engine_NativeEngine_nativeFlip(
        JNIEnv*, jclass, jlong handle, jboolean horizontal) {
    Layer* L = layer_from(handle);
    if (!L) return;
    std::vector<Pixel> src = L->px;
    for (int y = 0; y < L->h; ++y) {
        for (int x = 0; x < L->w; ++x) {
            int sx = horizontal ? (L->w - 1 - x) : x;
            int sy = horizontal ? y : (L->h - 1 - y);
            L->px[y * L->w + x] = src[sy * L->w + sx];
        }
    }
}

} // extern "C"
