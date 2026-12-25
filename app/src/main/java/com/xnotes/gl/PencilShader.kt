package com.xnotes.gl

import android.opengl.GLES30
import com.xnotes.core.model.Rgba
import com.xnotes.core.pencil.PencilGrain
import com.xnotes.core.pencil.PencilLead
import com.xnotes.core.pencil.PencilRaster
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Efnotes: the pencil on the graphics card. It places the triangles of [com.xnotes.core.pencil.PencilMesher]
 * just as [InkShader] places flat ink, and shades each pixel as [com.xnotes.core.pencil.PencilRaster] does on the
 * processor, from the same grain and the same [PencilLead], so ink looks the same under the pen and on the page.
 */
class PencilShader(contextGen: Int) : InkShader(contextGen, vertexSrc(DECLARED, LAST), FRAGMENT_SRC) {

    private val grain = grainTexture()

    override fun release() {
        super.release()
        GLES30.glDeleteTextures(1, intArrayOf(grain), 0)
    }

    /** Take the program back after another has drawn; the view [begin] gave it still stands. */
    fun resume() = program.use()

    /**
     * How the next triangles mark the paper, after [begin]: [lead]'s way in [color], at [zoom] pixels per content
     * pixel. A [premultiplied] result is for a layer of its own, the plain one for the canvas.
     */
    fun mark(lead: PencilLead, color: Rgba, alpha: Double, zoom: Double, premultiplied: Boolean) {
        // The sides fall away within the line, so what a pixel would miss between its samples is averaged in it.
        val taps = PencilRaster.fineness(zoom, lead.thinnest)
        program.set("uFullest", lead.fullest.toFloat())
        program.set("uLeast", lead.least.toFloat())
        program.set("uInk", color.r / 255f, color.g / 255f, color.b / 255f, alpha.coerceIn(0.0, 1.0).toFloat())
        program.set("uPremultiply", if (premultiplied) 1f else 0f)
        program.set("uTaps", taps)
        program.set("uLevel", PencilGrain.levelFor(zoom * taps).toFloat())
        program.set("uGrain", GRAIN_UNIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + GRAIN_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, grain)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun grainTexture(): Int {
        val name = IntArray(1)
        GLES30.glGenTextures(1, name, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + GRAIN_UNIT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, name[0])
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        PencilGrain.levels.forEachIndexed { level, heights ->
            val side = PencilGrain.SIZE shr level
            val bytes = ByteBuffer.allocateDirect(heights.size).order(ByteOrder.nativeOrder()).put(heights)
            bytes.position(0)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, level, GLES30.GL_R8, side, side, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, bytes)
        }
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAX_LEVEL, PencilGrain.LEVELS - 1)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        return name[0]
    }

    private companion object {
        /** A texture unit nothing else on the canvas binds. */
        const val GRAIN_UNIT = 1

        val DECLARED = """
            uniform float uFullest;
            uniform float uLeast;
            out vec2 vSide;
            out vec2 vGrain;
            out vec2 vPress;
        """

        /**
         * The rim's offset is as long as the line is wide there, and the vertex's alpha is the pressure that made it so
         * wide: the one over the other is how far out the vertex lies. It is 1 on the rim, which the offset's rounding is
         * kept from missing, and less only where the eraser cut across. The grain is taken before any drag, so it is
         * carried along with the line, and a chunk is a whole number of its tiles.
         *
         * The rim is then moved out by most of a pixel, and what is read there with it. A pixel is only shaded when its
         * middle is covered, and a line two pixels wide would lose every one it covers by less.
         */
        val LAST = """
                float wide = max(uFullest * mix(uLeast, 1.0, aColor.a), 1e-4);
                vSide = aOffset * uOffsetScale / wide;
                float reached = length(vSide);
                if (reached > 0.95) vSide /= reached;
                float shown = max(wide * uZoom * (uLifted > 0.5 ? uLinScale : 1.0), uMinHalfPx);
                float spread = 0.75 / shown;
                vec2 moved = spine * max(1.0, reach > 0.0 ? uMinHalfPx / reach : 1.0) * spread * uZoom;
                gl_Position.xy += vec2(moved.x, -moved.y) / uViewport * 2.0;
                vGrain = (aLocal + aOffset * uOffsetScale * spread) / ${PencilGrain.SPAN}.0;
                vSide *= 1.0 + spread;
                vPress = vec2(aColor.a, fade);
        """

        val FRAGMENT_SRC = """#version 300 es
            precision highp float;
            in vec2 vSide;
            in vec2 vGrain;
            in vec2 vPress;
            uniform sampler2D uGrain;
            uniform vec4 uInk;
            uniform float uLevel;
            uniform float uPremultiply;
            uniform int uTaps;
            out vec4 fragColor;

            float mark(vec2 off, vec2 at) {
                float u2 = dot(off, off);
                if (u2 >= 1.0) return 0.0;
                float side = pow(1.0 - pow(u2, ${PencilLead.SIDE_POWER / 2}), ${PencilLead.SIDE_ROUND});
                float reach = (${PencilLead.REACH} + ${PencilLead.REACH_PRESSED} * vPress.x) * mix(${PencilLead.SIDE_REACH}, 1.0, side);
                float height = textureLod(uGrain, at, uLevel).r;
                float d = clamp((reach + ${PencilLead.SOFTNESS / 2} - height) / ${PencilLead.SOFTNESS}, 0.0, 1.0);
                return d * d * (3.0 - 2.0 * d) * min(side * ${PencilLead.SIDE_FADE}, 1.0);
            }

            void main() {
                vec2 ox = dFdx(vSide);
                vec2 oy = dFdy(vSide);
                vec2 gx = dFdx(vGrain);
                vec2 gy = dFdy(vGrain);
                float sum = 0.0;
                for (int j = 0; j < uTaps; j++) {
                    for (int i = 0; i < uTaps; i++) {
                        vec2 d = (vec2(i, j) + 0.5) / float(uTaps) - 0.5;
                        sum += mark(vSide + ox * d.x + oy * d.y, vGrain + gx * d.x + gy * d.y);
                    }
                }
                float weight = mix(${PencilLead.LIGHT_SHARE}, 1.0, vPress.x) * ${PencilLead.DARKEST};
                float a = sum / float(uTaps * uTaps) * weight * vPress.y * uInk.a;
                fragColor = vec4(uInk.rgb * mix(1.0, a, uPremultiply), a);
            }
        """.trimIndent()
    }
}
