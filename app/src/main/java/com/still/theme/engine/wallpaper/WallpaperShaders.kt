package com.still.theme.engine.wallpaper

import com.still.theme.core.model.WallpaperStyle

/**
 * 4 curated flagship OpenGL ES 3.0 shaders built around razor-thin luminous line art,
 * OLED depth, early-out GPU performance optimizations, relative parallax, and touch reactions.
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
        uniform vec2 uOffset;
        uniform float uSeed;
        uniform vec2 uTilt;
        uniform vec2 uTouchPos;
        uniform float uTouchAge;
        uniform vec3 uBg;
        uniform vec3 uPrimary;
        uniform vec3 uSecondary;
        uniform vec3 uAccent;

        float hash21(vec2 p) {
            p = mod(p, 289.0);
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

        float pxSize() {
            return 1.0 / max(min(uResolution.x, uResolution.y), 1.0);
        }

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

        vec3 applyTouchFlare(vec3 col, float strength) {
            if (uTouchAge < 0.0 || uTouchAge > 1.45) return col;
            float td = touchDist();
            float tf = 1.0 - smoothstep(0.0, 1.45, uTouchAge);
            tf = tf * tf;
            // Whisper-soft organic atmospheric light scatter
            float spread = 0.055 + uTouchAge * 0.16;
            float softBloom = exp(-(td * td) / (spread * spread)) * 0.12;
            float total = softBloom * tf * strength;
            return mix(col, uAccent, clamp(total, 0.0, 0.22));
        }

        vec3 applyGrain(vec3 col, float amount) {
            float g = (hash21(gl_FragCoord.xy + fract(uSeed * 0.13) * 100.0) - 0.5) * amount;
            return clamp(col + g, 0.0, 1.0);
        }
    """.trimIndent()

    /**
     * 1. Phoenix Plume — signature sweeping ember feather strands rising from bottom-left
     * toward the right edge and up the screen, with traveling accent glow & adjustable sway.
     */
    private val PHOENIX_PLUME_BODY = """
        void main() {
            vec2 uv = vUv;
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float px = 1.0 / max(min(uResolution.x, uResolution.y), 1.0);

            float sweep = mix(0.42, 1.28, uScale);
            float strandCount = mix(6.0, 26.0, uComplexity);
            float glowAmt = mix(0.10, 1.0, uSoftness);
            float s = uSeed * 0.17;
            float t = uTime * 0.55;

            float originX = -0.08 + uOffset.x * 0.52;
            float originY = -0.04 + uOffset.y * 0.34;
            vec2 p = uv + uTilt * 0.075;
            float h = clamp(p.y - originY, -0.25, 1.35);

            vec3 col = uBg;

            vec2 cornerDist = vec2((p.x - (originX + 0.04)) * aspect, p.y - originY);
            float baseWash = exp(-dot(cornerDist, cornerDist) / mix(0.18, 0.55, uScale));
            col = mix(col, uPrimary, baseWash * (0.28 + glowAmt * 0.22));

            float lineThick = mix(0.9, 2.2, uSoftness) * px;
            float haloWidth = mix(0.008, 0.036, uSoftness);
            float haloCutoff = haloWidth * 4.5 + lineThick;
            float hClamped = clamp(h + 0.06, 0.001, 1.45);
            float swayBaseMask = smoothstep(0.0, 0.65, h);
            float swayBaseMask2 = smoothstep(0.05, 0.85, h);
            float baseSwayAmp = mix(0.006, 0.082, uMotion);

            // Subtle warm updraft rising along feather strands (no circular flash)
            float tActive = (uTouchAge >= 0.0 && uTouchAge < 1.50)
                ? (smoothstep(0.0, 0.14, uTouchAge) * (1.0 - smoothstep(0.18, 1.50, uTouchAge)))
                : 0.0;
            vec2 tPos = uTouchPos + uTilt * 0.075;
            float updraftY = tPos.y + uTouchAge * 0.34;

            for (int i = 0; i < 26; i++) {
                float fi = float(i);
                if (fi >= strandCount) break;
                float norm = fi / max(strandCount - 1.0, 1.0);

                float reach = mix(0.18, 1.06, norm) * sweep;
                float curvePower = mix(0.42, 1.15, norm);
                float baseCurveX = originX + pow(hClamped, curvePower) * reach;

                float swayAmt = baseSwayAmp * (0.45 + norm * 0.95);
                float flutter = sin(h * 3.8 - t * 0.58 + fi * 0.24 + s) * swayAmt * swayBaseMask
                              + cos(h * 1.9 + t * 0.34 + fi * 0.14 - s * 0.5) * (swayAmt * 0.42) * swayBaseMask2;
                float xCurve = baseCurveX + flutter + uTilt.x * (norm - 0.35) * 0.06;

                // Tactile feather breeze & quiet rising ember glint
                float touchEmber = 0.0;
                if (tActive > 0.001) {
                    float dxT = (xCurve - tPos.x) * aspect;
                    float dyUp = (p.y - updraftY) / 0.18;
                    float lateral = exp(-(dxT * dxT) / 0.045);
                    float wake = exp(-dyUp * dyUp) * lateral * tActive;
                    float rustle = dxT * inversesqrt(dxT * dxT + 0.014);
                    xCurve += (rustle * wake * 0.011) / max(aspect, 0.001);
                    touchEmber = wake * 0.38;
                }

                float dx = abs((p.x - xCurve) * aspect);
                if (dx > haloCutoff) continue;

                float tipFade = smoothstep(-0.05, 0.14, h) * (1.0 - smoothstep(mix(0.62, 1.02, 1.0 - norm * 0.32), 1.08, h));
                if (tipFade <= 0.001) continue;

                float core = (1.0 - smoothstep(lineThick * 0.45 - px, lineThick * 0.45 + px, dx)) * tipFade;
                float travelPhase = fract(h * 0.78 - t * (0.28 + norm * 0.14) + fi * 0.13 + s);
                float dp = (travelPhase - 0.5) / 0.18;
                float emberPulse = clamp(exp(-dp * dp) + touchEmber, 0.0, 1.15);

                float halo = exp(-dx / haloWidth) * tipFade * glowAmt * (0.08 + emberPulse * 0.34);

                vec3 strandColor = mix(uSecondary, uAccent, clamp(0.22 + norm * 0.4 + emberPulse * 0.75, 0.0, 1.0));
                col = mix(col, mix(uPrimary, uAccent, 0.75), halo * 0.65);
                col = mix(col, strandColor, core * clamp(0.48 + emberPulse * 0.52, 0.0, 1.0));
            }

            float emberDot = exp(-dot(cornerDist, cornerDist) / 0.04) * (0.14 + 0.1 * sin(t * 1.4));
            col = mix(col, uAccent, emberDot * glowAmt);

            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * 2. Luminous Ribbons — sculptural diagonal silk filament curves draping across OLED negative space
     * with glowing light crests, layered depth parallax, and plucked silk touch waves.
     */
    private val LUMINOUS_RIBBONS_BODY = """
        void main() {
            vec2 p = aspectUv();
            float px = pxSize();
            float curveAmp = mix(0.08, 0.32, uScale);
            float filamentCount = mix(6.0, 22.0, uComplexity);
            float glowAmt = mix(0.12, 1.0, uSoftness);
            float driftAmp = mix(0.01, 0.065, uMotion);
            float s = uSeed * 0.21;
            float t = uTime * 0.48;

            // Rotate coordinate space gracefully (~28 degrees diagonal drape)
            float ca = 0.8829;
            float sa = 0.4695;
            vec2 shifted = p - vec2(uOffset.x * 0.32, uOffset.y * 0.44);
            vec2 rp = vec2(shifted.x * ca - shifted.y * sa, shifted.x * sa + shifted.y * ca);

            vec3 col = uBg;

            // Soft diagonal atmospheric ribbon sheen
            float ribbonWash = exp(-(rp.y * rp.y) / mix(0.06, 0.24, uScale));
            col = mix(col, uPrimary, ribbonWash * (0.28 + glowAmt * 0.20));

            float lineW = mix(0.85, 2.1, uSoftness) * px;
            float haloW = mix(0.007, 0.032, uSoftness);
            float cutoff = haloW * 4.2 + lineW;

            // Delicate bidirectional silk pluck traveling horizontally along filaments
            float tActive = (uTouchAge >= 0.0 && uTouchAge < 1.45)
                ? (smoothstep(0.0, 0.08, uTouchAge) * (1.0 - smoothstep(0.12, 1.45, uTouchAge)))
                : 0.0;
            vec2 tpRaw = uTouchPos - 0.5;
            float asp = uResolution.x / max(uResolution.y, 1.0);
            if (asp >= 1.0) tpRaw.x *= asp; else tpRaw.y /= asp;
            tpRaw = tpRaw + uTilt * 0.085 - vec2(uOffset.x * 0.32, uOffset.y * 0.44);
            vec2 tRot = vec2(tpRaw.x * ca - tpRaw.y * sa, tpRaw.x * sa + tpRaw.y * ca);
            float pluckTravel = uTouchAge * 0.52;

            for (int i = 0; i < 22; i++) {
                float fi = float(i);
                if (fi >= filamentCount) break;
                float norm = fi / max(filamentCount - 1.0, 1.0); // 0..1 across bundle
                float spread = (norm - 0.5) * mix(0.16, 0.52, uScale);

                // Sculptural twisting ribbon fold (filaments cross & pinch softly like draped silk)
                float pinch = 0.35 + 0.65 * cos(rp.x * 2.1 + s + norm * 1.4 - t * 0.28);
                float mainWave = sin(rp.x * 2.4 + s + t * 0.32) * curveAmp
                               + sin(rp.x * 4.5 - s * 0.6 - t * 0.22 + fi * 0.16) * driftAmp;
                float yCurve = mainWave + spread * pinch + uTilt.y * (norm - 0.5) * 0.07;

                // Subtle silk-string traveling pluck along the filament axis (smooth C-infinity bow)
                float touchBoost = 0.0;
                if (tActive > 0.001) {
                    float dxAlong = abs(rp.x - tRot.x);
                    float diffY = yCurve - tRot.y;
                    float bandY = exp(-(diffY * diffY) / 0.045);
                    float wavePos = (dxAlong - pluckTravel) / 0.11;
                    float wTouch = exp(-wavePos * wavePos) * bandY * tActive;
                    float bow = diffY * inversesqrt(diffY * diffY + 0.009);
                    yCurve += bow * wTouch * 0.014 * sin((dxAlong - pluckTravel) * 18.0 + 1.57);
                    touchBoost = wTouch * 0.42;
                }

                float dy = abs(rp.y - yCurve);
                if (dy > cutoff) continue;

                float core = 1.0 - smoothstep(lineW * 0.45 - px, lineW * 0.45 + px, dy);

                // Traveling luminous shimmer gliding smoothly along each filament
                float glintPhase = fract(rp.x * 0.48 - t * (0.24 + norm * 0.10) + fi * 0.11 + s);
                float gp = (glintPhase - 0.5) / 0.20;
                float glint = exp(-gp * gp) + touchBoost * 0.85;

                float halo = exp(-dy / haloW) * glowAmt * (0.07 + glint * 0.34);
                float edgeFade = 1.0 - abs(norm - 0.5) * 0.65;

                vec3 fCol = mix(uSecondary, uAccent, clamp(0.25 + norm * 0.35 + glint * 0.72, 0.0, 1.0));
                col = mix(col, mix(uPrimary, uAccent, 0.72), halo * edgeFade * 0.64);
                col = mix(col, fCol, core * edgeFade * clamp(0.50 + glint * 0.50, 0.0, 1.0));
            }

            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * 3. Solar Corona — Architectural Astrolabe Eclipse: a locked-center razor-sharp perfect
     * eclipse circle with an inner optical crescent bounce, tangent-hugging diamond glint,
     * micro-degree astrolabe tick ring, and counter-rotating partial orbital arcs with drifting
     * luminous comet nodes.
     */
    private val SOLAR_CORONA_BODY = """
        void main() {
            const float PI = 3.14159265;
            const float TAU = 6.28318531;

            vec2 p = aspectUv();
            float px = pxSize();
            float radius = mix(0.18, 0.31, uScale);
            float arcCount = mix(4.0, 12.0, uComplexity);
            float glowAmt = mix(0.14, 1.0, uSoftness);
            float orbitSpeed = mix(0.04, 0.30, uMotion);
            float s = mod(uSeed, 997.0) * 0.29;
            float t = uTime;

            // Single locked center guarantees a mathematically perfect eclipse circle
            vec2 center = vec2(uOffset.x * 0.36, 0.10 + uOffset.y * 0.42);
            vec2 q = p - center;
            float r = length(q);
            float angle = atan(q.y, q.x);
            float dr = r - radius;

            vec3 col = uBg;

            // Smooth gliding crescent illumination around the limb
            float crescentAngle = s * 0.7 + t * orbitSpeed * 0.38;
            float cresDot = clamp(0.5 + 0.5 * cos(angle - crescentAngle), 0.001, 1.0);
            float crescent = 0.24 + 0.76 * pow(cresDot, 1.85);

            // Soft diffused outer coronal atmospheric wash
            float outerGlow = exp(-max(dr, 0.0) / mix(0.045, 0.20, uSoftness)) * smoothstep(radius * 0.96, radius, r);
            col = mix(col, uPrimary, outerGlow * (0.30 + glowAmt * 0.28) * crescent);

            // Subtle angular comet wake on tap (zero harsh circular flash)
            float tActive = (uTouchAge >= 0.0 && uTouchAge < 1.45)
                ? (smoothstep(0.0, 0.12, uTouchAge) * (1.0 - smoothstep(0.18, 1.45, uTouchAge)))
                : 0.0;
            vec2 tpRaw = uTouchPos - 0.5;
            float asp = uResolution.x / max(uResolution.y, 1.0);
            if (asp >= 1.0) tpRaw.x *= asp; else tpRaw.y /= asp;
            tpRaw += uTilt * 0.085;
            float touchAngle = atan(tpRaw.y - center.y, tpRaw.x - center.x);
            float touchWake = 0.0;
            if (tActive > 0.001) {
                float dA = abs(mod(angle - touchAngle + PI, TAU) - PI);
                float waveFront = uTouchAge * 1.45;
                float dw = (dA - waveFront) / 0.34;
                touchWake = exp(-(dw * dw)) * tActive;
            }

            float lineW = mix(0.85, 1.9, uSoftness) * px;
            float haloW = mix(0.005, 0.022, uSoftness);
            float haloCutoff = haloW * 4.0 + lineW;

            // 1. Subtle equatorial compass hairlines fading softly into OLED negative space
            float axisMinR = radius * 1.15;
            float axisMaxR = radius * 1.92;
            if (r > axisMinR && r < axisMaxR) {
                float axisMask = smoothstep(axisMinR, axisMinR + 0.05, r) * (1.0 - smoothstep(axisMaxR - 0.12, axisMaxR, r));
                float dHoriz = abs(q.y);
                float dVert = abs(q.x);
                float dAxis = min(dHoriz, dVert);
                if (dAxis < px * 2.5) {
                    float aLine = (1.0 - smoothstep(px * 0.25, px * 1.25, dAxis)) * axisMask * (0.12 + touchWake * 0.18);
                    col = mix(col, mix(uSecondary, uAccent, 0.5), aLine);
                }
            }

            // 2. Micro-degree astrolabe tick ring hugging outside the perfect circle
            float tickIn = radius * 1.048;
            float tickCardOut = radius * 1.112;
            if (r > tickIn - px * 2.0 && r < tickCardOut + px * 2.0) {
                float tickCount = 72.0;
                float cell = TAU / tickCount;
                float wrapped = mod(angle + PI + cell * 0.5, TAU);
                float tickIdx = floor(wrapped / cell);
                float tickPhase = wrapped - tickIdx * cell - cell * 0.5;
                float perpTick = abs(tickPhase) * r;

                float isCard = 1.0 - smoothstep(0.0, 0.5, min(mod(tickIdx, 18.0), 18.0 - mod(tickIdx, 18.0)));
                float isMajor = 1.0 - smoothstep(0.0, 0.5, min(mod(tickIdx, 6.0), 6.0 - mod(tickIdx, 6.0)));
                float tickOut = mix(mix(radius * 1.066, radius * 1.090, isMajor), tickCardOut, isCard);

                float radialMask = smoothstep(tickIn - px, tickIn + px, r) * (1.0 - smoothstep(tickOut - px, tickOut + px, r));
                float halfTickW = mix(px * 0.55, px * 0.95, isCard);
                float tickCore = (1.0 - smoothstep(halfTickW - px * 0.45, halfTickW + px * 0.65, perpTick)) * radialMask;
                float tickIntensity = mix(0.24, 0.72, max(isMajor * 0.6, isCard)) * (0.35 + 0.65 * crescent) + touchWake * 0.45;
                vec3 tickCol = mix(uSecondary, uAccent, 0.35 + isCard * 0.65);
                col = mix(col, tickCol, clamp(tickCore * tickIntensity, 0.0, 1.0));
            }

            // 3. Concentric partial astrolabe orbital arcs & drifting luminous comet nodes
            float maxArcR = radius * 1.88 + haloCutoff + 0.06;
            if (r > radius * 1.08 && r < maxArcR) {
                for (int i = 0; i < 12; i++) {
                    float fi = float(i);
                    if (fi >= arcCount) break;
                    float norm = fi / max(arcCount - 1.0, 1.0);

                    // Delicate layer parallax solely on outer astrolabe planes (hero circle stays locked!)
                    vec2 qArc = q + uTilt * (norm * 0.022);
                    float rArc = length(qArc);
                    float arcR = radius * (1.15 + norm * 0.56 + 0.024 * sin(fi * 2.1 + s));
                    float da = abs(rArc - arcR);
                    if (da > haloCutoff && da > 0.024) continue;

                    float aArc = atan(qArc.y, qArc.x);
                    float dir = mod(fi, 2.0) < 0.5 ? 1.0 : -1.0;
                    float layerSpeed = orbitSpeed * mix(0.18, 0.68, fract(fi * 0.618 + s * 0.23)) * dir;
                    float headAng = fi * 2.39996 + s * 1.3 + t * layerSpeed;
                    float arcSpan = mix(1.05, 2.75, fract(fi * 0.382 + s * 0.41));

                    // Leading arc fade (bright comet head tapering softly backward)
                    float behind = mod((headAng - aArc) * dir, TAU);
                    float primarySeg = (behind <= arcSpan)
                        ? smoothstep(0.0, 0.028, behind) * pow(max(1.0 - behind / arcSpan, 0.001), 1.45)
                        : 0.0;

                    // Subtle counter-balance ghost arc opposite the primary span
                    float behindOpp = mod((headAng + PI - aArc) * dir, TAU);
                    float oppSpan = arcSpan * 0.46;
                    float oppSeg = (behindOpp <= oppSpan)
                        ? smoothstep(0.0, 0.06, behindOpp) * (1.0 - smoothstep(oppSpan * 0.35, oppSpan, behindOpp)) * 0.32
                        : 0.0;

                    float segMask = max(primarySeg, oppSeg);
                    float layerFade = (1.0 - norm * 0.38) * (0.42 + 0.58 * crescent);

                    if (segMask > 0.002 && da < haloCutoff) {
                        float core = (1.0 - smoothstep(lineW * 0.45 - px, lineW * 0.45 + px, da)) * segMask;
                        float energy = clamp(primarySeg * 0.9 + touchWake * 0.55, 0.0, 1.15);
                        float halo = exp(-da / haloW) * glowAmt * segMask * (0.06 + energy * 0.24) * layerFade;
                        vec3 arcCol = mix(uSecondary, uAccent, clamp(0.28 + primarySeg * 0.65 + touchWake * 0.45, 0.0, 1.0));
                        col = mix(col, mix(uPrimary, uAccent, 0.72), clamp(halo * 0.62, 0.0, 0.75));
                        col = mix(col, arcCol, clamp(core * layerFade * (0.46 + energy * 0.54), 0.0, 1.0));
                    }

                    // Crisp drifting comet node bead at the head of alternating & inner arcs
                    if (mod(fi, 2.0) < 0.5 || fi < 3.0) {
                        vec2 headPt = vec2(cos(headAng), sin(headAng)) * arcR;
                        vec2 dBead = qArc - headPt;
                        float b2 = dot(dBead, dBead);
                        if (b2 < 0.0025) {
                            float beadDist = sqrt(b2);
                            float beadR = mix(px * 1.9, px * 3.4, 1.0 - norm * 0.35);
                            float beadCore = 1.0 - smoothstep(beadR - px * 0.8, beadR + px * 0.8, beadDist);
                            float beadGlow = exp(-b2 / mix(0.00014, 0.00058, uSoftness)) * (0.45 + glowAmt * 0.55);
                            float bFade = (1.0 - norm * 0.32) * (0.62 + 0.38 * crescent + touchWake * 0.35);
                            col = mix(col, uAccent, clamp((beadGlow * 0.58 + beadCore) * bFade, 0.0, 1.0));
                        }
                    }
                }
            }

            // 4. Exact concentric inner velvet shadow disc + optical inner crescent bounce
            float innerMask = 1.0 - smoothstep(-px * 1.2, px * 1.2, dr);
            if (innerMask > 0.001) {
                float innerBounce = exp(-max(-dr, 0.0) / mix(0.012, 0.042, uSoftness)) * pow(cresDot, 2.8);
                vec3 discCol = mix(uBg, mix(uPrimary, uAccent, 0.55), innerBounce * (0.14 + glowAmt * 0.14 + touchWake * 0.18));
                col = mix(col, discCol, innerMask);
            }

            // 5. Razor-sharp perfect eclipse rim + tangent-hugging anisotropic diamond glint
            float rimW = mix(1.1, 2.4, uSoftness) * px;
            float rimCore = 1.0 - smoothstep(rimW * 0.45 - px * 0.8, rimW * 0.45 + px * 0.8, abs(dr));
            float rimHalo = exp(-abs(dr) / mix(0.0045, 0.020, uSoftness)) * glowAmt;

            vec2 uDir = vec2(cos(crescentAngle), sin(crescentAngle));
            vec2 tDir = vec2(-uDir.y, uDir.x);
            vec2 rel = q - uDir * radius;
            float dRadial = dot(rel, uDir);
            float dTang = dot(rel, tDir);
            float glintArc = exp(-(dTang * dTang) / mix(0.0018, 0.0068, uSoftness))
                * exp(-(dRadial * dRadial) / mix(0.000035, 0.00014, uSoftness));
            float glintPin = exp(-dot(rel, rel) / mix(0.00038, 0.0013, uSoftness)) * (0.45 + glowAmt * 0.40);

            col = mix(col, mix(uPrimary, uAccent, 0.85), clamp(rimHalo * (crescent * 0.72 + touchWake * 0.38), 0.0, 0.85));
            col = mix(
                col,
                uAccent,
                clamp(rimCore * (0.42 + crescent * 0.58 + touchWake * 0.45) + glintArc * 0.72 + glintPin * 0.52, 0.0, 1.0)
            );

            col = applyGrain(col, 0.014);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    /**
     * 4. Crest Horizon — atmospheric rolling ridges grounded cleanly to the bottom edge,
     * each crest traced by a razor-thin luminous rim-light hairline and soft drifting valley mist.
     */
    private val CREST_HORIZON_BODY = """
        void main() {
            vec2 p = vUv;
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float px = 1.0 / max(uResolution.y, 1.0);
            float horizon = clamp(mix(0.24, 0.52, uScale) + uOffset.y * 0.24, 0.10, 0.78);
            float ridgeShiftX = uOffset.x * 0.48;
            float ridgeCount = mix(3.0, 6.0, uComplexity);
            float mistSoft = mix(0.05, 0.18, uSoftness);
            float driftSpeed = mix(0.006, 0.032, uMotion);
            float s = mod(uSeed, 997.0) * 0.173;

            vec3 sky = mix(uPrimary, uBg, smoothstep(horizon - 0.10, 0.98, p.y));
            float hg = (p.y - (horizon + 0.07)) / 0.26;
            sky = mix(sky, mix(uBg, uAccent, 0.24), exp(-hg * hg) * 0.45);
            vec3 col = sky;

            float rimW = mix(1.0, 2.6, uSoftness) * px;
            float halfW = max(rimW * 0.5, px * 0.65);
            // Soft horizontal dawn skim gliding sideways across the ridges on tap
            float tActive = (uTouchAge >= 0.0 && uTouchAge < 1.45)
                ? (smoothstep(0.0, 0.16, uTouchAge) * (1.0 - smoothstep(0.22, 1.45, uTouchAge)))
                : 0.0;
            float skimOffset = uTouchAge * 0.34;

            for (int i = 0; i < 6; i++) {
                float fi = float(i);
                if (fi >= ridgeCount) break;
                float norm = fi / max(ridgeCount - 1.0, 1.0); // 0 far .. 1 near

                float baseH = mix(horizon + 0.20, horizon - 0.16, norm);
                float shiftX = uTilt.x * mix(0.015, 0.09, norm) - ridgeShiftX * mix(0.65, 1.15, norm);
                float shiftY = uTilt.y * mix(0.01, 0.055, norm);
                float pxS = p.x + shiftX;
                float pyS = p.y + shiftY;

                float speed = uTime * driftSpeed * (0.6 + norm * 0.9);
                float amp = mix(0.052, 0.088, 1.0 - norm * 0.22);

                // Smooth C-infinity multi-harmonic ridge profile (zero grid seams on any GPU)
                float f1 = mix(4.1, 6.8, norm);
                float f2 = f1 * 1.93;
                float f3 = f1 * 3.17;
                float f4 = f1 * 5.03;

                float ph1 = s + fi * 1.91 + speed * 3.2;
                float ph2 = -s * 0.73 + fi * 2.67 - speed * 1.9;
                float ph3 = s * 1.29 + fi * 4.13 + speed * 1.1;
                float ph4 = -s * 0.51 + fi * 3.37 + speed * 0.6;

                float a1 = amp * 0.54;
                float a2 = amp * 0.28;
                float a3 = amp * 0.13;
                float a4 = amp * 0.05;

                float ridgeH = baseH
                    + sin(pxS * f1 + ph1) * a1
                    + sin(pxS * f2 + ph2) * a2
                    + cos(pxS * f3 + ph3) * a3
                    + sin(pxS * f4 + ph4) * a4;

                // Analytic derivative for true uniform perpendicular hairline width on all slopes
                float dRidgeDx = cos(pxS * f1 + ph1) * (a1 * f1)
                    + cos(pxS * f2 + ph2) * (a2 * f2)
                    - sin(pxS * f3 + ph3) * (a3 * f3)
                    + cos(pxS * f4 + ph4) * (a4 * f4);
                float slopeScreen = dRidgeDx / max(aspect, 0.001);

                // Grounded ridge fill with gentle mist feather
                float edgeFeather = mix(mistSoft * 0.42, mistSoft * 0.10, norm);
                float mask = smoothstep(ridgeH + edgeFeather, ridgeH - edgeFeather, pyS);

                vec3 ridgeTone = mix(uBg, uPrimary, mix(0.65, 0.35, norm));
                ridgeTone = mix(ridgeTone, uSecondary, norm * 0.42);

                float depth = clamp((ridgeH - pyS) / max(baseH + 0.25, 0.2), 0.0, 1.0);
                vec3 groundedColor = mix(ridgeTone, uBg, smoothstep(0.15, 0.95, depth) * 0.72);
                col = mix(col, groundedColor, mask * mix(0.68, 0.98, norm));

                // Signature razor-thin luminous rim-light tracing the crest silhouette
                float distCrest = abs(pyS - ridgeH);
                if (distCrest < mistSoft * 1.5) {
                    float perpDist = distCrest * inversesqrt(1.0 + slopeScreen * slopeScreen);
                    float shimmerPhase = fract(pxS * 0.75 - uTime * (0.08 + norm * 0.06) + fi * 0.21 + s);
                    float sp = (shimmerPhase - 0.5) / 0.24;
                    float shimmer = 0.45 + 0.55 * exp(-sp * sp);
                    if (tActive > 0.001) {
                        float dxTap = abs(p.x - uTouchPos.x) * aspect;
                        float dyRidge = abs(ridgeH - uTouchPos.y);
                        float ds = (dxTap - skimOffset) / 0.14;
                        float skim = exp(-(ds * ds)) * exp(-(dyRidge * dyRidge) / 0.045);
                        shimmer += skim * tActive * 0.36;
                    }

                    float rimCore = 1.0 - smoothstep(halfW - px * 0.75, halfW + px * 0.75, perpDist);
                    float rimGlow = exp(-perpDist / mix(0.008, 0.032, uSoftness)) * (0.14 + norm * 0.24) * shimmer;

                    vec3 rimCol = mix(uSecondary, uAccent, 0.45 + norm * 0.55);
                    col = mix(col, rimCol, clamp(rimGlow * (0.35 + uSoftness * 0.55), 0.0, 0.85));
                    col = mix(col, uAccent, clamp(rimCore * shimmer * mix(0.32, 0.88, norm), 0.0, 1.0));
                }

                // Delicate horizontal mist veil floating softly between ridges
                float dv = (pyS - (ridgeH - 0.055)) / (mistSoft * 0.9);
                float veil = exp(-dv * dv);
                col = mix(col, mix(uBg, uPrimary, 0.5), veil * (1.0 - norm * 0.65) * 0.22);
            }

            col = applyTouchFlare(col, 0.06);
            col = applyGrain(col, 0.016);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    fun fragmentShaderFor(style: WallpaperStyle): String {
        val body = when (style) {
            WallpaperStyle.PHOENIX_PLUME -> PHOENIX_PLUME_BODY
            WallpaperStyle.LUMINOUS_RIBBONS -> LUMINOUS_RIBBONS_BODY
            WallpaperStyle.SOLAR_CORONA -> SOLAR_CORONA_BODY
            WallpaperStyle.CREST_HORIZON -> CREST_HORIZON_BODY
        }
        return "$COMMON_HEADER\n$body"
    }
}
