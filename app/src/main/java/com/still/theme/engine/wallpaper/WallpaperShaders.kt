package com.still.theme.engine.wallpaper

import com.still.theme.core.model.WallpaperStyle

/**
 * Unified OpenGL ES 3.0 shaders driving preview, offscreen high-res static export, and StillLiveWallpaperService.
 * Uses aspect-correct coordinates normalized to the shorter axis so portrait phone screens,
 * live wallpapers, and previews share identical framing and scale.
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
        uniform float uMotion;
        uniform float uSeed;
        uniform vec2 uTilt;
        uniform vec2 uTouchPos;
        uniform float uTouchAge;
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
            for (int i = 0; i < 4; i++) {
                sum += amp * valueNoise(p);
                p = rot * p * 2.02 + vec2(1.7, 9.2);
                amp *= 0.5;
            }
            return sum;
        }

        /**
         * Aspect-correct centered coordinates normalized so the shorter side spans [-0.5, 0.5].
         * On a portrait phone, X is always [-0.5, 0.5] and Y spans roughly [-1.1, 1.1] — never zoomed or cropped.
         */
        vec2 aspectUv() {
            vec2 p = vUv - 0.5;
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            if (aspect >= 1.0) {
                p.x *= aspect;
            } else {
                p.y /= aspect;
            }
            return p + uTilt * 0.085;
        }

        /**
         * One pixel size in aspectUv() space for crisp hairline anti-aliasing at any resolution.
         */
        float pxSize() {
            return 1.0 / max(min(uResolution.x, uResolution.y), 1.0);
        }

        /**
         * Aspect-correct distance from current fragment to the active touch point.
         */
        float touchDist() {
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            vec2 d = vUv - uTouchPos;
            if (aspect >= 1.0) {
                d.x *= aspect;
            } else {
                d.y /= aspect;
            }
            return length(d);
        }

        /**
         * Subtle universal hairline ripple + soft accent bloom (zero cost when uTouchAge >= 1.9).
         */
        vec3 applyTouchRipple(vec3 col, float strength) {
            if (uTouchAge < 0.0 || uTouchAge > 1.85) return col;
            float d = touchDist();
            float px = pxSize();
            float radius = uTouchAge * 0.56;
            float fade = (1.0 - smoothstep(0.0, 1.85, uTouchAge));
            fade = fade * fade;

            float ring = 1.0 - smoothstep(px * 1.2, px * 4.5, abs(d - radius));
            float dw = (d - radius) / 0.065;
            float softWave = exp(-dw * dw);
            float bloom = exp(-d * d / 0.04) * exp(-uTouchAge * 2.4);
            float total = (ring * 0.42 + softWave * 0.16 + bloom * 0.22) * fade * strength;
            return mix(col, uAccent, clamp(total, 0.0, 0.72));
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
            float spread = mix(0.42, 0.95, uScale);
            float drift = mix(0.16, 0.48, uComplexity);
            float t = uTime * 0.65;

            vec2 c1 = vec2(sin(t * 0.31 + s) * drift, cos(t * 0.24 + s * 1.7) * drift * 1.45);
            vec2 c2 = vec2(cos(t * 0.27 + s * 2.3) * drift * 0.9, sin(t * 0.35 + s * 0.8) * drift * 1.3);
            vec2 c3 = vec2(sin(t * 0.22 + s * 3.1 + 2.1) * drift * 0.75, cos(t * 0.19 + s * 2.9 + 1.2) * drift * 1.5);

            float w1 = exp(-dot(p - c1, p - c1) / (spread * spread * 1.15));
            float w2 = exp(-dot(p - c2, p - c2) / (spread * spread * 0.95));
            float w3 = exp(-dot(p - c3, p - c3) / (spread * spread * 0.85));

            vec3 col = uBg;
            col = mix(col, uPrimary, clamp(w1 * 0.78, 0.0, 1.0));
            col = mix(col, uSecondary, clamp(w2 * 0.64, 0.0, 1.0));
            col = mix(col, uAccent, clamp(w3 * 0.46, 0.0, 1.0));

            col = applyTouchRipple(col, 0.85);
            col = applyGrain(col, mix(0.012, 0.052, uSoftness));
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * Minimalist architectural fine-line curves drifting gracefully across expansive negative space.
     */
    private val FINE_LINES_BODY = """
        void main() {
            vec2 p = aspectUv();
            float px = pxSize();
            float spacing = mix(0.032, 0.095, uScale);
            float lineCount = mix(5.0, 14.0, uComplexity);
            float weight = mix(0.85, 2.8, uSoftness) * px;
            float s = uSeed * 0.17;
            float t = uTime * 0.38;

            vec3 col = uBg;

            float tActive = (uTouchAge >= 0.0 && uTouchAge < 1.85) ? (1.0 - smoothstep(0.0, 1.85, uTouchAge)) : 0.0;
            float tRadius = uTouchAge * 0.52;
            vec2 tCenter = uTouchPos - 0.5;
            float tAspect = uResolution.x / max(uResolution.y, 1.0);
            if (tAspect >= 1.0) tCenter.x *= tAspect; else tCenter.y /= tAspect;

            for (int i = 0; i < 14; i++) {
                float fi = float(i);
                if (fi >= lineCount) break;
                float norm = (fi / max(lineCount - 1.0, 1.0)) - 0.5;
                float yBase = norm * lineCount * spacing;

                // Gentle organic bend with calm harmonic drift
                float wave = sin(p.x * 2.1 + s + fi * 0.22 + t * 0.45) * (0.09 + 0.05 * sin(s * 1.3 + fi * 0.14))
                           + sin(p.x * 4.2 - s * 0.7 + fi * 0.11 - t * 0.28) * 0.028;
                float yCurve = yBase + wave;
                float rippleSheen = 0.0;
                if (tActive > 0.001) {
                    float dtc = length(vec2(p.x, yCurve) - tCenter);
                    float band = exp(-((dtc - tRadius) * (dtc - tRadius)) / 0.012);
                    // Plucked silk string deflection away from touch center
                    yCurve += sign(yCurve - tCenter.y + 0.0001) * band * tActive * 0.036;
                    rippleSheen = band * tActive;
                }
                float d = abs(p.y - yCurve);

                // Analytical hairline anti-aliasing
                float stroke = 1.0 - smoothstep(weight * 0.5 - px, weight * 0.5 + px, d);

                // Subtle fade toward outer lines for airy gallery depth
                float centerFade = 1.0 - abs(norm) * 0.65;
                vec3 inkCol = mix(uSecondary, uAccent, clamp(0.35 + 0.35 * sin(fi * 0.5 + s) + rippleSheen * 0.65, 0.0, 1.0));
                col = mix(col, inkCol, stroke * clamp(centerFade * 0.72 + rippleSheen * 0.42, 0.0, 1.0));
            }

            col = applyTouchRipple(col, 0.55);
            col = applyGrain(col, 0.015);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val SILK_WAVES_BODY = """
        void main() {
            vec2 p = aspectUv();
            float scale = mix(1.4, 3.2, uScale);
            float layers = mix(3.0, 6.0, uComplexity);
            float soft = mix(0.035, 0.18, uSoftness);
            float s = uSeed * 0.11;

            vec3 col = uBg;

            for (int i = 0; i < 6; i++) {
                float fi = float(i);
                if (fi >= layers) break;
                float norm = fi / max(layers - 1.0, 1.0);
                float baseY = mix(0.32, -0.58, norm);
                float phase = fi * 1.05 + s + uTime * (0.14 + norm * 0.08);
                float wave = sin(p.x * scale + phase) * 0.075
                           + sin(p.x * scale * 0.55 - phase * 0.6) * 0.045;
                float dist = p.y - (baseY + wave);

                float body = smoothstep(soft, -soft * 0.85, dist);
                float sheen = exp(-abs(dist) / (soft * 0.7 + 0.025));

                vec3 bandCol = mix(uPrimary, uSecondary, norm * 0.85);
                bandCol = mix(bandCol, uAccent, sheen * 0.24);
                col = mix(col, bandCol, body * mix(0.34, 0.72, norm));
            }

            col = applyGrain(col, 0.018);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val ACOUSTIC_RIPPLES_BODY = """
        void main() {
            vec2 p = aspectUv();
            float px = pxSize();
            float spacing = mix(0.045, 0.12, uScale);
            float rings = mix(4.0, 11.0, uComplexity);
            float weight = mix(0.9, 3.0, uSoftness) * px;
            float s = uSeed * 0.19;

            vec2 origin = vec2(sin(s) * 0.14, cos(s * 1.3) * 0.22);
            float dist = length(p - origin);
            float phase = dist - uTime * 0.06;

            float ringIdx = floor(phase / spacing);
            float local = abs(mod(phase, spacing) - spacing * 0.5);
            float stroke = 1.0 - smoothstep(weight * 0.5 - px, weight * 0.5 + px, local);

            float outerFade = 1.0 - smoothstep(rings * spacing * 0.55, rings * spacing * 1.05, dist);
            float centerTint = exp(-dist * dist * 5.0) * 0.22;

            vec3 col = mix(uBg, uPrimary, centerTint);
            vec3 inkCol = mix(uSecondary, uAccent, clamp(0.25 + 0.5 * sin(ringIdx * 0.6 + s), 0.0, 1.0));
            col = mix(col, inkCol, stroke * outerFade * 0.78);

            col = applyGrain(col, 0.015);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * Ultra-minimalist single-stroke line art: a serene open arc, subtle tangent line, and vast breathing room.
     */
    private val SINGLE_ARC_BODY = """
        float sdArc(vec2 p, float r, float startAngle, float halfSpan) {
            float angle = atan(p.y, p.x);
            float diff = mod(angle - startAngle + 3.14159265, 6.28318530) - 3.14159265;
            if (abs(diff) <= halfSpan) {
                return abs(length(p) - r);
            }
            vec2 a1 = vec2(cos(startAngle + halfSpan), sin(startAngle + halfSpan)) * r;
            vec2 a2 = vec2(cos(startAngle - halfSpan), sin(startAngle - halfSpan)) * r;
            return min(length(p - a1), length(p - a2));
        }

        void main() {
            vec2 p = aspectUv();
            float px = pxSize();
            float radius = mix(0.24, 0.44, uScale);
            float strokes = mix(1.0, 4.0, uComplexity);
            float weight = mix(1.0, 3.2, uSoftness) * px;
            float s = uSeed * 0.29;
            float t = uTime * 0.08;

            vec3 col = uBg;

            // Subtle soft atmospheric wash behind the arc
            vec2 center = vec2(sin(s) * 0.08, cos(s * 0.9) * 0.14);
            float wash = exp(-dot(p - center, p - center) / (radius * radius * 2.2));
            col = mix(col, uPrimary, wash * 0.26);

            // Primary open arc
            float d1 = sdArc(p - center, radius, s * 0.6 + t, 2.05);
            float l1 = 1.0 - smoothstep(weight * 0.5 - px, weight * 0.5 + px, d1);
            col = mix(col, uAccent, l1 * 0.85);

            // Quiet second inner/offset arc
            if (strokes > 1.6) {
                float d2 = sdArc(p - center, radius * 0.72, s * 0.6 + 2.4 - t * 0.7, 1.55);
                float l2 = 1.0 - smoothstep(weight * 0.42 - px, weight * 0.42 + px, d2);
                col = mix(col, uSecondary, l2 * 0.62);
            }

            // Minimal hairline horizon / plumb line
            if (strokes > 2.5) {
                float yLine = center.y - radius * 0.42;
                float lenMask = 1.0 - smoothstep(radius * 0.85, radius * 1.1, abs(p.x - center.x));
                float d3 = abs(p.y - yLine);
                float l3 = (1.0 - smoothstep(weight * 0.32 - px, weight * 0.32 + px, d3)) * lenMask;
                col = mix(col, uAccent, l3 * 0.45);
            }

            // Tiny focal dot resting near the arc
            if (strokes > 3.4) {
                float dotAngle = s * 0.6 + t + 2.45;
                vec2 dotPos = center + vec2(cos(dotAngle), sin(dotAngle)) * radius;
                float d4 = length(p - dotPos) - max(weight * 2.2, 0.008);
                float l4 = 1.0 - smoothstep(-px, px, d4);
                col = mix(col, uAccent, l4 * 0.9);
            }

            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * Soft, grounded atmospheric horizon mist — smooth rolling ridges fading seamlessly into valley fog.
     * No sharp cutoffs or floating slabs.
     */
    private val HORIZON_MIST_BODY = """
        void main() {
            vec2 p = vUv;
            float horizon = mix(0.24, 0.50, uScale);
            float ridgeCount = mix(3.0, 5.0, uComplexity);
            float mistSoft = mix(0.06, 0.20, uSoftness);
            float s = uSeed * 0.13;

            // Calm continuous sky gradient
            vec3 sky = mix(uPrimary, uBg, smoothstep(horizon - 0.08, 0.98, p.y));

            // Soft diffused horizon glow
            float hGlow = exp(-pow((p.y - (horizon + 0.06)) / 0.24, 2.0));
            sky = mix(sky, mix(uBg, uAccent, 0.20), hGlow * 0.42);

            vec3 col = sky;

            // Paint from far ridge (lightest, haziest) to near ridge (grounded all the way to bottom y=0)
            for (int i = 0; i < 5; i++) {
                float fi = float(i);
                if (fi >= ridgeCount) break;
                float norm = fi / max(ridgeCount - 1.0, 1.0); // 0 = far, 1 = near foreground

                float baseH = mix(horizon + 0.18, horizon - 0.14, norm);
                float speed = uTime * (0.010 + norm * 0.012);
                float xFreq = mix(1.4, 2.3, norm);
                float amp = mix(0.055, 0.085, 1.0 - norm * 0.3);

                // Smooth rolling curve (low-frequency sine + gentle fBM, never jagged)
                float ridgeH = baseH
                    + sin(p.x * xFreq * 3.14159 + s + fi * 1.9 + speed * 4.0) * amp * 0.55
                    + (fbm(vec2(p.x * (1.2 + norm * 0.8) + s + speed, fi * 2.7)) - 0.5) * amp * 0.9;

                // Soft feathered edge (larger mist feather on far hills, crisper near foreground)
                float ridgeShiftX = uTilt.x * mix(0.015, 0.085, norm);
                float ridgeShiftY = uTilt.y * mix(0.01, 0.055, norm);
                float pxS = p.x + ridgeShiftX;
                float pyS = p.y + ridgeShiftY;
                float ridgeHShift = baseH
                    + sin(pxS * xFreq * 3.14159 + s + fi * 1.9 + speed * 4.0) * amp * 0.55
                    + (fbm(vec2(pxS * (1.2 + norm * 0.8) + s + speed, fi * 2.7)) - 0.5) * amp * 0.9;
                float edgeFeather = mix(mistSoft * 0.55, mistSoft * 0.22, norm);
                float mask = smoothstep(ridgeHShift + edgeFeather, ridgeHShift - edgeFeather, pyS);

                // Atmospheric valley haze rising from below each ridge — keeps base grounded & rich
                vec3 ridgeTone = mix(uPrimary, uSecondary, 0.25 + norm * 0.55);
                ridgeTone = mix(ridgeTone, uAccent, norm * norm * 0.58);

                // Blend gently into mist at the base of distant ridges, ground foreground fully
                float depth = clamp((ridgeHShift - pyS) / max(baseH + 0.25, 0.2), 0.0, 1.0);
                vec3 groundedColor = mix(mix(ridgeTone, uBg, (1.0 - norm) * 0.32), ridgeTone, smoothstep(0.0, 0.65, depth));

                col = mix(col, groundedColor, mask * mix(0.58, 0.96, norm));

                // Delicate horizontal mist veil floating softly between layers
                float dv = (pyS - (ridgeHShift - 0.05)) / (mistSoft * 0.85);
                float veil = exp(-dv * dv);
                col = mix(col, mix(uBg, uPrimary, 0.45), veil * (1.0 - norm * 0.72) * 0.24);
            }

            col = applyTouchRipple(col, 0.72);
            col = applyGrain(col, 0.018);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val FROSTED_ORBS_BODY = """
        void main() {
            vec2 p = aspectUv();
            float radius = mix(0.14, 0.28, uScale);
            float count = mix(2.0, 4.0, uComplexity);
            float frost = mix(0.09, 0.30, uSoftness);
            float s = uSeed * 0.29;

            float d = 10.0;
            for (int i = 0; i < 4; i++) {
                float fi = float(i);
                if (fi >= count) break;
                vec2 center = vec2(
                    sin(uTime * (0.16 + fi * 0.03) + fi * 2.1 + s) * 0.20,
                    cos(uTime * (0.13 + fi * 0.03) + fi * 1.7 + s * 0.8) * 0.36
                );
                float r = radius * mix(0.75, 1.12, hash21(vec2(fi, s)));
                float orb = length(p - center) - r;
                d = sminPoly(d, orb, frost + 0.06);
            }

            float inside = 1.0 - smoothstep(-frost, frost * 0.65, d);
            float innerGrad = clamp(1.0 - smoothstep(-radius * 1.4, 0.0, d), 0.0, 1.0);

            vec3 col = uBg;
            col = mix(col, mix(uPrimary, uSecondary, vUv.y), inside * 0.74);
            col = mix(col, uAccent, inside * innerGrad * 0.34);

            col = applyTouchRipple(col, 0.75);
            col = applyGrain(col, mix(0.014, 0.044, uSoftness));
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    private val DOT_MATRIX_BODY = """
        void main() {
            vec2 p = aspectUv();
            float density = mix(8.0, 18.0, uScale);
            float waveAmt = mix(0.28, 0.9, uComplexity);
            float soft = mix(0.03, 0.16, uSoftness);
            float s = uSeed * 0.19;

            vec2 gridUv = p * density;
            vec2 cell = floor(gridUv) + 0.5;
            vec2 local = fract(gridUv) - 0.5;
            vec2 worldCell = cell / density;

            float wave = 0.5 + 0.5 * sin(worldCell.x * 4.0 + worldCell.y * 2.8 + uTime * 0.45 + s);
            float n = fbm(worldCell * 2.2 + vec2(s * 0.1, uTime * 0.06));
            float energy = clamp(mix(wave, n, 0.5) * waveAmt + (1.0 - waveAmt) * 0.35, 0.0, 1.0);

            float dotRadius = mix(0.035, 0.24, energy);
            float d = length(local) - dotRadius;
            float mask = 1.0 - smoothstep(-soft, soft, d);

            vec3 dotCol = mix(uPrimary, uSecondary, smoothstep(0.25, 0.75, energy));
            dotCol = mix(dotCol, uAccent, smoothstep(0.72, 0.98, energy));

            vec3 col = mix(uBg, dotCol, mask * 0.85);
            col = applyTouchRipple(col, 0.80);
            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * Phoenix Plume — crisp pixel-thin streamlined feather curves sweeping upward from the bottom-left corner
     * across to the right edge and rising up the side of the screen, with a live traveling accent glow.
     */
    private val PHOENIX_PLUME_BODY = """
        void main() {
            vec2 uv = vUv;
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float px = 1.0 / max(min(uResolution.x, uResolution.y), 1.0);

            // Wide slider variation
            float sweep = mix(0.42, 1.28, uScale);
            float strandCount = mix(5.0, 26.0, uComplexity);
            float glowAmt = mix(0.08, 1.0, uSoftness);
            float s = uSeed * 0.17;
            float t = uTime * 0.55;

            // Gentle corner-origin parallax for authentic depth
            vec2 p = (uv + uTilt * 0.075);
            // Normalized height along screen (0 bottom .. 1 top)
            float h = clamp(p.y, -0.25, 1.25);

            vec3 col = uBg;

            // Ambient warm feather base glow anchored in bottom-left corner
            vec2 cornerDist = vec2(p.x * aspect, p.y) - vec2(-0.04, -0.04);
            float baseWash = exp(-dot(cornerDist, cornerDist) / mix(0.18, 0.55, uScale));
            col = mix(col, uPrimary, baseWash * (0.28 + glowAmt * 0.22));

            // Flowing feather barb curves sweeping bottom-left -> right -> up along right side
            float lineThick = mix(0.9, 2.2, uSoftness) * px;
            float haloWidth = mix(0.008, 0.036, uSoftness);
            float haloCutoff = haloWidth * 4.5 + lineThick;
            float hClamped = clamp(h + 0.06, 0.001, 1.35);
            float swayBaseMask = smoothstep(0.0, 0.65, h);
            float swayBaseMask2 = smoothstep(0.05, 0.85, h);
            float baseSwayAmp = mix(0.006, 0.082, uMotion);

            for (int i = 0; i < 26; i++) {
                float fi = float(i);
                if (fi >= strandCount) break;
                float norm = fi / max(strandCount - 1.0, 1.0); // 0 inner spine .. 1 outer tip

                // S-curve sweep: rises from bottom-left (x≈-0.08), sweeps gracefully right & climbs upward
                float reach = mix(0.18, 1.06, norm) * sweep;
                float curvePower = mix(0.42, 1.15, norm);
                float baseCurveX = -0.08 + pow(hClamped, curvePower) * reach;

                // Organic feather sway controlled directly by the Sway & Flow slider (uMotion)
                float swayAmt = baseSwayAmp * (0.45 + norm * 0.95);
                float flutter = sin(h * 3.8 - t * 0.58 + fi * 0.24 + s) * swayAmt * swayBaseMask
                              + cos(h * 1.9 + t * 0.34 + fi * 0.14 - s * 0.5) * (swayAmt * 0.42) * swayBaseMask2;
                float xCurve = baseCurveX + flutter + uTilt.x * (norm - 0.35) * 0.06;

                // Distance in aspect-corrected space for uniform razor-sharp pixel width
                float dx = abs((p.x - xCurve) * aspect);
                // Early skip: avoids exp/smoothstep math on ~90% of pixels far from this strand
                if (dx > haloCutoff) continue;

                float tipFade = smoothstep(-0.05, 0.14, h) * (1.0 - smoothstep(mix(0.62, 1.02, 1.0 - norm * 0.32), 1.08, h));
                if (tipFade <= 0.001) continue;

                // Primary razor-thin pixel line
                float core = (1.0 - smoothstep(lineThick * 0.45 - px, lineThick * 0.45 + px, dx)) * tipFade;

                // Traveling live accent glow rising smoothly along each curved strand
                float travelPhase = fract(h * 0.78 - t * (0.28 + norm * 0.14) + fi * 0.13 + s);
                float dp = (travelPhase - 0.5) / 0.18;
                float emberPulse = exp(-dp * dp);

                // Delicate soft halo glow around the line, amplified by traveling pulse
                float halo = exp(-dx / haloWidth) * tipFade * glowAmt * (0.08 + emberPulse * 0.34);

                vec3 strandColor = mix(uSecondary, uAccent, clamp(0.22 + norm * 0.4 + emberPulse * 0.75, 0.0, 1.0));
                col = mix(col, mix(uPrimary, uAccent, 0.75), halo * 0.65);
                col = mix(col, strandColor, core * (0.48 + emberPulse * 0.52));
            }

            // Soft sweeping accent rim highlight near bottom-left plume origin
            float emberDot = exp(-dot(cornerDist, cornerDist) / 0.04) * (0.14 + 0.1 * sin(t * 1.4));
            col = mix(col, uAccent, emberDot * glowAmt);

            // Warm ember flare surge from tap position across the feather lines
            if (uTouchAge >= 0.0 && uTouchAge < 1.85) {
                float td = touchDist();
                float tr = uTouchAge * 0.62;
                float tf = 1.0 - smoothstep(0.0, 1.85, uTouchAge);
                tf = tf * tf;
                float flareRing = exp(-((td - tr) * (td - tr)) / 0.008) * tf;
                float flareCore = exp(-td * td / 0.032) * exp(-uTouchAge * 2.6);
                col = mix(col, uAccent, clamp((flareRing * 0.38 + flareCore * 0.34), 0.0, 0.75));
            }

            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * Circuit Trace — ultra-minimalist orthogonal + 45° chamfered pixel-crisp traces
     * with tiny glowing dots gliding smoothly along the lines and clean via nodes.
     */
    private val CIRCUIT_TRACE_BODY = """
        float sdSegment(vec2 p, vec2 a, vec2 b) {
            vec2 pa = p - a;
            vec2 ba = b - a;
            float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-6), 0.0, 1.0);
            return length(pa - ba * h);
        }

        void main() {
            vec2 p = aspectUv();
            float px = pxSize();
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float halfH = (aspect >= 1.0) ? 0.5 : (0.5 / aspect);
            float halfW = (aspect >= 1.0) ? (0.5 * aspect) : 0.5;

            // Wide slider variation
            float gridScale = mix(0.22, 0.075, uScale);
            float traceCount = mix(3.0, 12.0, uComplexity);
            float lineW = mix(0.9, 2.8, uSoftness) * px;
            float s = uSeed * 0.31;
            float t = uTime * 0.65;

            vec3 col = uBg;

            // Whisper-faint architectural dot-grid backdrop for tactile precision
            vec2 grid = abs(fract((p / gridScale) + 0.5) - 0.5) * gridScale;
            float crossDot = 1.0 - smoothstep(px * 0.8, px * 1.6, length(grid));
            col = mix(col, uPrimary, crossDot * 0.28);

            for (int i = 0; i < 12; i++) {
                float fi = float(i);
                if (fi >= traceCount) break;
                float norm = fi / max(traceCount - 1.0, 1.0);
                float r1 = hash21(vec2(fi + 1.3, s));
                float r2 = hash21(vec2(fi + 4.7, s * 1.7));
                float r3 = hash21(vec2(fi + 9.1, s * 2.3));

                // Subtle per-layer parallax depth
                vec2 tp = p + uTilt * (norm - 0.4) * 0.045;

                // Clean orthogonal + 45° chamfered 3-segment PCB trace
                float laneX = mix(-halfW * 0.82, halfW * 0.82, (fi + 0.5) / traceCount);
                laneX += (r1 - 0.5) * gridScale * 0.6;
                float jogDir = (r2 > 0.5) ? 1.0 : -1.0;
                float jogSize = mix(0.08, 0.28, r3);
                float startY = -halfH * (0.45 + r1 * 0.58);
                float jogY = mix(-halfH * 0.38, halfH * 0.35, r2);
                float endY = halfH * (0.35 + r3 * 0.62);

                vec2 a = vec2(laneX, startY);
                vec2 b = vec2(laneX, jogY);
                vec2 c = vec2(laneX + jogDir * jogSize, jogY + jogSize);
                vec2 d = vec2(c.x, endY);

                float d1 = sdSegment(tp, a, b);
                float d2 = sdSegment(tp, b, c);
                float d3 = sdSegment(tp, c, d);
                float traceDist = min(d1, min(d2, d3));

                // Crisp pixel-width trace line
                float lineMask = 1.0 - smoothstep(lineW * 0.5 - px, lineW * 0.5 + px, traceDist);
                vec3 traceCol = mix(uPrimary, uSecondary, 0.45 + 0.35 * norm);
                col = mix(col, traceCol, lineMask * 0.72);

                // Clean terminal via-nodes (tiny crisp hollow circles at endpoints)
                float nodeOuter = max(lineW * 3.2, 0.009);
                float ringA = 1.0 - smoothstep(lineW * 0.6 - px, lineW * 0.6 + px, abs(length(tp - a) - nodeOuter));
                float ringD = 1.0 - smoothstep(lineW * 0.6 - px, lineW * 0.6 + px, abs(length(tp - d) - nodeOuter));
                col = mix(col, uSecondary, max(ringA, ringD) * 0.78);

                // Compute arc-length parameter for smooth constant-speed traveling dot along a->b->c->d
                float len1 = length(b - a);
                float len2 = length(c - b);
                float len3 = length(d - c);
                float totalLen = max(len1 + len2 + len3, 0.001);

                float dir = (r3 > 0.4) ? 1.0 : -1.0;
                float speed = mix(0.20, 0.46, r1);
                float headFrac = fract((dir > 0.0 ? t : -t) * speed + r2 * 3.7);
                float headDist = headFrac * totalLen;

                vec2 dotPos;
                if (headDist <= len1) {
                    dotPos = mix(a, b, headDist / max(len1, 1e-5));
                } else if (headDist <= len1 + len2) {
                    dotPos = mix(b, c, (headDist - len1) / max(len2, 1e-5));
                } else {
                    dotPos = mix(c, d, (headDist - len1 - len2) / max(len3, 1e-5));
                }

                // Crisp moving data dot + soft tiny glow halo (skip expensive exp when far away)
                float toDot = length(tp - dotPos);
                if (toDot < 0.22) {
                    float dotRadius = max(lineW * 2.1, 0.0065);
                    float dotCore = 1.0 - smoothstep(dotRadius - px, dotRadius + px, toDot);
                    float dotGlow = exp(-toDot / (dotRadius * 3.8)) * mix(0.18, 0.55, uSoftness);
                    float trail = exp(-toDot / 0.14) * lineMask * 0.65;
                    col = mix(col, uAccent, clamp(dotGlow + trail, 0.0, 1.0));
                    col = mix(col, uAccent, dotCore);
                }
            }

            col = applyTouchRipple(col, 1.05);
            col = applyGrain(col, 0.013);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    fun fragmentShaderFor(style: WallpaperStyle): String {
        val body = when (style) {
            WallpaperStyle.MESH_AURORA -> MESH_AURORA_BODY
            WallpaperStyle.FINE_LINES -> FINE_LINES_BODY
            WallpaperStyle.SILK_WAVES -> SILK_WAVES_BODY
            WallpaperStyle.ACOUSTIC_RIPPLES -> ACOUSTIC_RIPPLES_BODY
            WallpaperStyle.SINGLE_ARC -> SINGLE_ARC_BODY
            WallpaperStyle.HORIZON_MIST -> HORIZON_MIST_BODY
            WallpaperStyle.FROSTED_ORBS -> FROSTED_ORBS_BODY
            WallpaperStyle.DOT_MATRIX -> DOT_MATRIX_BODY
            WallpaperStyle.PHOENIX_PLUME -> PHOENIX_PLUME_BODY
            WallpaperStyle.CIRCUIT_TRACE -> CIRCUIT_TRACE_BODY
        }
        return "$COMMON_HEADER\n$body"
    }
}
