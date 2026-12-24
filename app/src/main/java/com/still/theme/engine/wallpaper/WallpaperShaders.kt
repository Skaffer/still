package com.still.theme.engine.wallpaper

import com.still.theme.core.model.WallpaperStyle

/**
 * Unified OpenGL ES 3.0 shaders driving preview, offscreen high-res static export, and StillLiveWallpaperService.
 * All 8 styles are deterministic from uSeed and expose the same uniform interface.
 */
object WallpaperShaders {

    val VERTEX_SHADER = """
        #version 300 es
        layout(location = 0) in vec2 aPosition;
        out vec2 vUv;
        void main() {
            vUv = aPosition * 0.5 + 0.5;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """.trimIndent()

    private val COMMON_HEADER = """
        #version 300 es
        precision highp float;

        in vec2 vUv;
        out vec4 fragColor;

        uniform vec2 uResolution;
        uniform float uTime;
        uniform float uScale;
        uniform float uComplexity;
        uniform float uSoftness;
        uniform float uSeed;
        uniform vec2 uTilt;
        uniform vec3 uBg;
        uniform vec3 uPrimary;
        uniform vec3 uSecondary;
        uniform vec3 uAccent;

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm(vec2 p) {
            float sum = 0.0;
            float amp = 0.5;
            mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
            for (int i = 0; i < 5; i++) {
                sum += amp * valueNoise(p);
                p = rot * p * 2.03 + vec2(1.7, 9.2);
                amp *= 0.5;
            }
            return sum;
        }

        vec2 aspectUv() {
            vec2 p = vUv - 0.5;
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            p.x *= aspect;
            return p + uTilt * 0.06;
        }

        vec3 applyGrain(vec3 col, float amount) {
            float g = (hash21(gl_FragCoord.xy + fract(uSeed * 0.13) * 100.0) - 0.5) * amount;
            return clamp(col + g, 0.0, 1.0);
        }

        float sminPoly(float a, float b, float k) {
            float h = clamp(0.5 + 0.5 * (b - a) / max(k, 0.001), 0.0, 1.0);
            return mix(b, a, h) - k * h * (1.0 - h);
        }
    """.trimIndent()

    private val MESH_AURORA_BODY = """
        void main() {
            vec2 p = aspectUv();
            float s = uSeed * 0.071;
            float spread = mix(0.28, 0.72, uScale);
            float drift = mix(0.18, 0.52, uComplexity);
            float t = uTime;

            vec2 c1 = vec2(sin(t * 0.31 + s) * drift, cos(t * 0.24 + s * 1.7) * drift * 1.1);
            vec2 c2 = vec2(cos(t * 0.27 + s * 2.3) * drift * 0.9, sin(t * 0.35 + s * 0.8) * drift);
            vec2 c3 = vec2(sin(t * 0.22 + s * 3.1 + 2.1) * drift, cos(t * 0.19 + s * 2.9 + 1.2) * drift);
            vec2 c4 = vec2(cos(t * 0.29 + s * 1.3 + 4.2) * drift * 0.8, sin(t * 0.26 + s * 2.1 + 3.4) * drift);

            float w1 = exp(-dot(p - c1, p - c1) / (spread * spread * 1.2));
            float w2 = exp(-dot(p - c2, p - c2) / (spread * spread * 0.95));
            float w3 = exp(-dot(p - c3, p - c3) / (spread * spread * 0.85));
            float w4 = exp(-dot(p - c4, p - c4) / (spread * spread * 0.65));

            vec3 col = uBg;
            col = mix(col, uPrimary, clamp(w1 * 0.88, 0.0, 1.0));
            col = mix(col, uSecondary, clamp(w2 * 0.78, 0.0, 1.0));
            col = mix(col, uAccent, clamp(w3 * 0.62, 0.0, 1.0));
            col = mix(col, mix(uPrimary, uAccent, 0.45), clamp(w4 * 0.42, 0.0, 1.0));

            // Subtle breathing vignette for matte calm depth
            float vig = 1.0 - smoothstep(0.45, 1.35, length(p));
            col = mix(uBg, col, mix(0.72, 1.0, vig));
            col = applyGrain(col, mix(0.012, 0.055, uSoftness));
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val TOPO_CONTOURS_BODY = """
        void main() {
            vec2 p = aspectUv();
            float zoom = mix(1.4, 3.6, uScale);
            float levels = mix(6.0, 18.0, uComplexity);
            float lineW = mix(0.035, 0.13, uSoftness);
            vec2 offset = vec2(uSeed * 0.19, uSeed * 0.37) + vec2(uTime * 0.035, -uTime * 0.025);

            float h = fbm(p * zoom + offset);
            float scaled = h * levels;
            float dist = abs(fract(scaled - 0.5) - 0.5);
            float aa = fwidth(scaled) * 1.1;
            float line = 1.0 - smoothstep(lineW - aa, lineW + aa, dist);

            // Emphasize every 4th major contour
            float majorScaled = h * (levels * 0.25);
            float majorDist = abs(fract(majorScaled - 0.5) - 0.5);
            float majorAa = fwidth(majorScaled) * 1.1;
            float majorLine = 1.0 - smoothstep(lineW * 0.42 - majorAa, lineW * 0.42 + majorAa, majorDist);

            // Soft elevation tint underneath contours
            vec3 col = mix(uBg, uPrimary, smoothstep(0.22, 0.82, h) * 0.45);
            col = mix(col, uSecondary, clamp(line * 0.68, 0.0, 1.0));
            col = mix(col, uAccent, clamp(majorLine * 0.82, 0.0, 1.0));
            col = applyGrain(col, 0.018);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val SILK_WAVES_BODY = """
        void main() {
            vec2 p = aspectUv();
            float scale = mix(1.6, 4.2, uScale);
            float layers = mix(3.0, 8.0, uComplexity);
            float soft = mix(0.018, 0.14, uSoftness);
            float s = uSeed * 0.11;

            vec3 col = mix(uBg, uPrimary, smoothstep(-0.6, 0.6, vUv.y) * 0.28);

            for (int i = 0; i < 8; i++) {
                float fi = float(i);
                if (fi >= layers) break;
                float norm = fi / max(layers - 1.0, 1.0);
                float baseY = mix(-0.46, 0.42, norm);
                float phase = fi * 0.92 + s + uTime * (0.16 + norm * 0.10);
                float wave = sin(p.x * scale + phase) * 0.085
                           + sin(p.x * scale * 0.52 - phase * 0.65) * 0.055;
                float dist = p.y - (baseY + wave);

                // Soft fabric fold shadow + silk edge highlight
                float body = smoothstep(soft, -soft, dist);
                float sheen = exp(-abs(dist) / (soft * 0.95 + 0.018));

                vec3 bandCol = mix(uPrimary, uSecondary, norm);
                bandCol = mix(bandCol, uAccent, sheen * 0.34);
                col = mix(col, bandCol, body * mix(0.45, 0.85, norm));
            }

            col = applyGrain(col, 0.02);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val ACOUSTIC_RIPPLES_BODY = """
        void main() {
            vec2 p = aspectUv();
            float freq = mix(14.0, 36.0, uScale);
            float sources = mix(1.0, 3.0, uComplexity);
            float soft = mix(0.12, 0.58, uSoftness);
            float s = uSeed * 0.17;

            vec2 e1 = vec2(sin(s) * 0.18, cos(s * 1.3) * 0.22);
            vec2 e2 = vec2(cos(s * 2.1) * 0.26, sin(s * 1.9) * 0.26);
            vec2 e3 = vec2(sin(s * 3.3) * 0.22, -cos(s * 0.8) * 0.30);

            float d1 = length(p - e1);
            float field = sin(d1 * freq - uTime * 0.9) * exp(-d1 * 1.25);

            if (sources > 1.5) {
                float d2 = length(p - e2);
                field += sin(d2 * freq * 0.92 - uTime * 0.78 + 1.2) * exp(-d2 * 1.35) * 0.75;
            }
            if (sources > 2.3) {
                float d3 = length(p - e3);
                field += sin(d3 * freq * 1.08 - uTime * 0.7 + 2.5) * exp(-d3 * 1.5) * 0.55;
            }

            float ring = smoothstep(-soft, soft, field);
            float crest = smoothstep(0.62, 0.98, field);

            vec3 col = mix(uBg, uPrimary, ring * 0.62);
            col = mix(col, uSecondary, smoothstep(0.25, 0.9, field) * 0.55);
            col = mix(col, uAccent, crest * 0.52);

            col = applyGrain(col, 0.018);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val SWISS_GEOMETRY_BODY = """
        void main() {
            vec2 p = aspectUv();
            float prop = mix(0.22, 0.44, uScale);
            float forms = mix(2.0, 5.0, uComplexity);
            float edge = mix(0.002, 0.045, uSoftness);
            float s = uSeed * 0.23;

            vec3 col = uBg;

            // Quiet proportional grid lines
            vec2 g = abs(fract(p * 3.0 + 0.5) - 0.5);
            float grid = 1.0 - smoothstep(0.003, 0.008, min(g.x, g.y));
            col = mix(col, uPrimary, grid * 0.20);

            // Large Bauhaus disc
            vec2 c1 = vec2(sin(s) * 0.16 + sin(uTime * 0.12) * 0.015, cos(s * 1.2) * 0.18);
            float d1 = length(p - c1) - prop;
            col = mix(col, uPrimary, (1.0 - smoothstep(-edge, edge, d1)) * 0.92);

            // Offset intersecting arc / half-disc
            vec2 c2 = vec2(cos(s * 1.7) * 0.18, sin(s * 0.9) * 0.20 + cos(uTime * 0.1) * 0.015);
            float d2 = max(length(p - c2) - prop * 0.78, -(p.y - c2.y));
            col = mix(col, uSecondary, (1.0 - smoothstep(-edge, edge, d2)) * 0.88);

            if (forms > 2.5) {
                // Crisp accent circle
                vec2 c3 = vec2(-sin(s * 2.1) * 0.20, -cos(s * 1.6) * 0.22);
                float d3 = length(p - c3) - prop * 0.36;
                col = mix(col, uAccent, (1.0 - smoothstep(-edge, edge, d3)) * 0.95);
            }

            if (forms > 3.5) {
                // Minimal rectangular monolith
                vec2 rPos = p - vec2(sin(s * 3.1) * 0.22, cos(s * 2.4) * 0.12);
                vec2 q = abs(rPos) - vec2(prop * 0.22, prop * 0.95);
                float d4 = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
                col = mix(col, uBg, (1.0 - smoothstep(-edge, edge, d4)) * 0.72);
            }

            if (forms > 4.4) {
                // Thin orbital ring
                float ring = abs(length(p - c1 * 0.4) - prop * 1.24) - 0.008;
                col = mix(col, uAccent, (1.0 - smoothstep(-edge, edge, ring)) * 0.75);
            }

            col = applyGrain(col, 0.016);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val HORIZON_MIST_BODY = """
        void main() {
            vec2 p = vUv;
            float horizon = mix(0.28, 0.56, uScale);
            float ridges = mix(3.0, 6.0, uComplexity);
            float mist = mix(0.08, 0.34, uSoftness);
            float s = uSeed * 0.13;

            // Quiet vertical atmospheric sky
            vec3 sky = mix(uPrimary, uBg, smoothstep(0.35, 1.0, p.y));
            // Soft diffused sun/glow disk
            vec2 sunPos = vec2(0.5 + sin(s) * 0.22, horizon + 0.18);
            float sunDist = length((p - sunPos) * vec2(uResolution.x / max(uResolution.y, 1.0), 1.0));
            sky = mix(sky, mix(uBg, uAccent, 0.28), exp(-sunDist * sunDist * 9.0) * 0.65);

            vec3 col = sky;

            for (int i = 0; i < 6; i++) {
                float fi = float(i);
                if (fi >= ridges) break;
                float norm = fi / max(ridges - 1.0, 1.0);
                float baseH = horizon + (1.0 - norm) * 0.24 - norm * 0.16;
                float driftX = uTime * (0.012 + norm * 0.014) + fi * 3.17 + s;
                float ridgeH = baseH
                    + (valueNoise(vec2(p.x * (2.6 + fi * 1.1) + driftX, fi * 2.1 + s)) - 0.5) * 0.15
                    + (valueNoise(vec2(p.x * (6.2 + fi * 2.0) - driftX * 0.6, fi * 4.7)) - 0.5) * 0.045;

                float mask = smoothstep(ridgeH + 0.004, ridgeH - 0.004, p.y);
                float fog = exp(-max(ridgeH - p.y, 0.0) / mist);
                vec3 layerCol = mix(uSecondary, uAccent, norm * 0.72);
                layerCol = mix(layerCol, uBg, fog * (0.55 - norm * 0.22));
                col = mix(col, layerCol, mask);
            }

            col = applyGrain(col, 0.02);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val FROSTED_ORBS_BODY = """
        void main() {
            vec2 p = aspectUv();
            float radius = mix(0.11, 0.24, uScale);
            float count = mix(3.0, 6.0, uComplexity);
            float frost = mix(0.05, 0.28, uSoftness);
            float s = uSeed * 0.29;

            float d = 10.0;
            for (int i = 0; i < 6; i++) {
                float fi = float(i);
                if (fi >= count) break;
                vec2 center = vec2(
                    sin(uTime * (0.20 + fi * 0.03) + fi * 2.1 + s) * 0.26,
                    cos(uTime * (0.17 + fi * 0.04) + fi * 1.7 + s * 0.8) * 0.34
                );
                float r = radius * mix(0.68, 1.15, hash21(vec2(fi, s)));
                float orb = length(p - center) - r;
                d = sminPoly(d, orb, frost + 0.05);
            }

            float inside = 1.0 - smoothstep(-frost, frost * 0.55, d);
            float rim = exp(-abs(d) / (frost * 0.35 + 0.02));
            float innerGrad = clamp(1.0 - smoothstep(-radius * 1.4, 0.0, d), 0.0, 1.0);

            vec3 col = uBg;
            col = mix(col, mix(uPrimary, uSecondary, vUv.y), inside * 0.86);
            col = mix(col, uAccent, inside * innerGrad * 0.42);
            col = mix(col, mix(uAccent, uBg, 0.4), rim * 0.28);

            col = applyGrain(col, mix(0.014, 0.042, uSoftness));
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val DOT_MATRIX_BODY = """
        void main() {
            vec2 p = aspectUv();
            float density = mix(10.0, 26.0, uScale);
            float waveAmt = mix(0.35, 1.0, uComplexity);
            float soft = mix(0.02, 0.16, uSoftness);
            float s = uSeed * 0.19;

            vec2 gridUv = p * density;
            vec2 cell = floor(gridUv) + 0.5;
            vec2 local = fract(gridUv) - 0.5;
            vec2 worldCell = cell / density;

            float wave = 0.5 + 0.5 * sin(worldCell.x * 5.2 + worldCell.y * 3.8 + uTime * 0.65 + s);
            float n = fbm(worldCell * 2.8 + vec2(s * 0.1, uTime * 0.08));
            float energy = clamp(mix(wave, n, 0.55) * waveAmt + (1.0 - waveAmt) * 0.45, 0.0, 1.0);

            float dotRadius = mix(0.05, 0.41, energy);
            float d = length(local) - dotRadius;
            float mask = 1.0 - smoothstep(-soft, soft, d);

            vec3 dotCol = mix(uPrimary, uSecondary, smoothstep(0.2, 0.72, energy));
            dotCol = mix(dotCol, uAccent, smoothstep(0.68, 0.96, energy));

            vec3 col = mix(uBg, dotCol, mask);
            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    fun fragmentShaderFor(style: WallpaperStyle): String {
        val body = when (style) {
            WallpaperStyle.MESH_AURORA -> MESH_AURORA_BODY
            WallpaperStyle.TOPO_CONTOURS -> TOPO_CONTOURS_BODY
            WallpaperStyle.SILK_WAVES -> SILK_WAVES_BODY
            WallpaperStyle.ACOUSTIC_RIPPLES -> ACOUSTIC_RIPPLES_BODY
            WallpaperStyle.SWISS_GEOMETRY -> SWISS_GEOMETRY_BODY
            WallpaperStyle.HORIZON_MIST -> HORIZON_MIST_BODY
            WallpaperStyle.FROSTED_ORBS -> FROSTED_ORBS_BODY
            WallpaperStyle.DOT_MATRIX -> DOT_MATRIX_BODY
        }
        return "$COMMON_HEADER\n$body"
    }
}
