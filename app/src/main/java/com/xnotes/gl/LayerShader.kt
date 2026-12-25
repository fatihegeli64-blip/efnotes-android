package com.xnotes.gl

import android.opengl.GLES30

/** Efnotes: a texture laid over a target of its own size, pixel on pixel, in whatever blend is set. */
class LayerShader(contextGen: Int) {

    private val program = GlProgram.build(VERTEX_SRC, FRAGMENT_SRC, contextGen)

    fun draw(texture: Int) {
        program.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        program.set("uLayer", 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private companion object {
        /** One triangle that covers the whole viewport. */
        val VERTEX_SRC = """#version 300 es
            void main() {
                vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
                gl_Position = vec4(p, 0.0, 1.0);
            }
        """.trimIndent()

        val FRAGMENT_SRC = """#version 300 es
            precision mediump float;
            uniform sampler2D uLayer;
            out vec4 fragColor;
            void main() { fragColor = texelFetch(uLayer, ivec2(gl_FragCoord.xy), 0); }
        """.trimIndent()
    }
}
