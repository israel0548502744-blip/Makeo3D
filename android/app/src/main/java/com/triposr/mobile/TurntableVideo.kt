package com.triposr.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES30
import android.opengl.GLUtils
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A short vertical video of the model turning once, with a "Made with Sculpzy" mark, for
 * sharing on TikTok, Instagram or WhatsApp. Drawn with the viewer's own renderer into the
 * encoder's input surface (no pixel copies), H.264 in MP4. With the photo it was made from, the
 * video opens on the photo and a line passes over it, leaving the model in its place.
 */
object TurntableVideo {
    private const val W = 720
    private const val H = 1280
    private const val FPS = 30
    private const val SECONDS = 6

    fun render(ctx: Context, mesh: Mesh, out: File, photo: Bitmap? = null, progress: (Float) -> Unit) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val input = codec.createInputSurface()
        codec.start()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        val info = MediaCodec.BufferInfo()

        fun drain(end: Boolean) {
            if (end) codec.signalEndOfInputStream()
            while (true) {
                val i = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start() }
                    i >= 0 -> {
                        val buf = codec.getOutputBuffer(i)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && track >= 0) muxer.writeSampleData(track, buf, info)
                        codec.releaseOutputBuffer(i, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        EGL14.eglInitialize(display, IntArray(2), 0, IntArray(2), 1)
        val configs = arrayOfNulls<EGLConfig>(1)
        EGL14.eglChooseConfig(display, intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, 0x3142 /* EGL_RECORDABLE_ANDROID */, 1,
            EGL14.EGL_NONE), 0, configs, 0, 1, IntArray(1), 0)
        val context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        val surface = EGL14.eglCreateWindowSurface(display, configs[0], input, intArrayOf(EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(display, surface, surface, context)
        try {
            val r = MeshRenderer()
            r.onSurfaceCreated(null, null)
            r.upload(mesh)
            r.onSurfaceChanged(null, W, H)
            r.pitch = if (photo == null) 12f else 6f
            // Clear of the label at the top and the mark at the bottom.
            r.distance = Framing.distance(mesh, W.toFloat() / H, r.pitch, side = 0.9f, top = 0.72f, bottom = 0.7f)
            val mark = Layer(mark(ctx), 0, H - 160)
            val before = photo?.let { Layer(opening(it), 0, 0) }
            val beforeLabel = photo?.let { Layer(label(ctx, tr("לפני")), (W - 220) / 2, 70) }
            val afterLabel = photo?.let { Layer(label(ctx, tr("אחרי")), (W - 220) / 2, 70) }
            val hold = if (photo == null) 0 else (FPS * PHOTO_SECONDS).toInt()
            val wipe = if (photo == null) 0 else (FPS * WIPE_SECONDS).toInt()
            val frames = hold + wipe + FPS * SECONDS
            for (f in 0 until frames) {
                val turn = ((f - hold - wipe) / (FPS * SECONDS).toFloat()).coerceAtLeast(0f)
                // From the photo the turn starts slowly, facing the way the photo does.
                r.yaw = if (photo == null) 30f + 360f * turn else 360f * (0.4f * turn + 0.6f * turn * turn * (3 - 2 * turn))
                r.onDrawFrame(null)
                if (afterLabel != null && f < hold + wipe + FPS * 2) afterLabel.draw()
                if (before != null && f < hold + wipe) {
                    // The photo covers what the line has not passed yet.
                    val x = if (f < hold) 0 else (W * (f - hold + 1f) / wipe).toInt()
                    GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
                    GLES30.glScissor(x, 0, (W - x).coerceAtLeast(0), H)
                    before.draw(); beforeLabel!!.draw()
                    if (x > 0) {
                        GLES30.glScissor((x - 3).coerceAtLeast(0), 0, 6, H)
                        GLES30.glClearColor(1f, 1f, 1f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                        GLES30.glClearColor(0.071f, 0.066f, 0.106f, 1f)
                    }
                    GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
                }
                mark.draw()
                EGLExt.eglPresentationTimeANDROID(display, surface, f * 1_000_000_000L / FPS)
                EGL14.eglSwapBuffers(display, surface)
                drain(false)
                progress((f + 1f) / frames)
            }
            drain(true)
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
            codec.stop(); codec.release(); input.release()
            runCatching { muxer.stop() }; muxer.release()
        }
    }

    /** Where the model starts to replace the photo, and how long that takes. */
    private const val PHOTO_SECONDS = 1.5f
    private const val WIPE_SECONDS = 0.9f

    /** The photo for the opening: whole, on a soft dark copy of itself that fills the frame. */
    internal fun opening(photo: Bitmap, w: Int = W, h: Int = H): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        fun fit(b: Bitmap, s: Float) = android.graphics.RectF((w - b.width * s) / 2, (h - b.height * s) / 2, (w + b.width * s) / 2, (h + b.height * s) / 2)
        // Shrunk to a few pixels and stretched back: a cheap blur.
        var soft = photo
        while (soft.width > 24 && soft.height > 24) soft = Bitmap.createScaledBitmap(soft, soft.width / 2, soft.height / 2, true)
        c.drawBitmap(soft, null, fit(soft, maxOf(w / soft.width.toFloat(), h / soft.height.toFloat())), smooth)
        c.drawColor(Color.argb(150, 10, 8, 20))
        c.drawBitmap(photo, null, fit(photo, minOf(w * 0.92f / photo.width, h * 0.72f / photo.height)), smooth)
        return out
    }

    private fun font(ctx: Context) = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/Rubik-Bold.ttf") }.getOrDefault(Typeface.DEFAULT_BOLD)

    /** "Before" or "after", as a small label at the top. */
    private fun label(ctx: Context, text: String): Bitmap = Bitmap.createBitmap(220, 84, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it)
        c.drawRoundRect(0f, 0f, 220f, 84f, 42f, 42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(255, 40, 34, 66) })
        c.drawText(text, 110f, 56f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 42f; typeface = font(ctx); textAlign = Paint.Align.CENTER })
    }

    /** The "Made with Sculpzy" mark at the bottom. */
    private fun mark(ctx: Context): Bitmap = Bitmap.createBitmap(W, 160, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it)
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 52f; typeface = font(ctx); textAlign = Paint.Align.CENTER }
        val small = Paint(big).apply { textSize = 30f; color = Color.argb(200, 220, 210, 255) }
        c.drawText("Sculpzy", W / 2f, 70f, big)
        val line = tr("מתמונה אחת למודל תלת־ממד, ישירות בטלפון")
        // Other languages are longer: the line shrinks to stay whole.
        small.textSize *= (W * 0.92f / small.measureText(line)).coerceAtMost(1f)
        c.drawText(line, W / 2f, 120f, small)
    }

    /** A picture laid over the frame at ([left], [top]) in pixels from the top left corner. */
    private class Layer(bmp: Bitmap, left: Int, top: Int) {
        private val program: Int
        private val tex = IntArray(1)
        private val quad: java.nio.FloatBuffer

        init {
            GLES30.glGenTextures(1, tex, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            // x, y, u, v (the bitmap's first row is its top).
            val x0 = -1f + 2f * left / W; val x1 = x0 + 2f * bmp.width / W
            val y1 = 1f - 2f * top / H; val y0 = y1 - 2f * bmp.height / H
            val v = floatArrayOf(x0, y0, 0f, 1f, x1, y0, 1f, 1f, x0, y1, 0f, 0f, x1, y1, 1f, 0f)
            bmp.recycle()
            quad = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(v).also { it.position(0) }
            program = link(
                "#version 300 es\nlayout(location=0) in vec2 aPos; layout(location=1) in vec2 aUv; out vec2 vUv;\n" +
                    "void main() { vUv = aUv; gl_Position = vec4(aPos, 0.0, 1.0); }",
                "#version 300 es\nprecision mediump float; in vec2 vUv; uniform sampler2D uTex; out vec4 o;\n" +
                    "void main() { o = texture(uTex, vUv); }")
        }

        fun draw() {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            GLES30.glUseProgram(program)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            GLES30.glDisableVertexAttribArray(2); GLES30.glDisableVertexAttribArray(3)
            quad.position(0)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quad)
            quad.position(2)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quad)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTex"), 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        }

        private fun link(vs: String, fs: String): Int {
            fun compile(type: Int, src: String) = GLES30.glCreateShader(type).also {
                GLES30.glShaderSource(it, src); GLES30.glCompileShader(it)
            }
            return GLES30.glCreateProgram().also {
                GLES30.glAttachShader(it, compile(GLES30.GL_VERTEX_SHADER, vs))
                GLES30.glAttachShader(it, compile(GLES30.GL_FRAGMENT_SHADER, fs))
                GLES30.glLinkProgram(it)
            }
        }
    }
}
