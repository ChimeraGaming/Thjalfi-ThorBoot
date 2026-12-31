package com.chimeragaming.thorboot

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** Places decoded video frames on the output with the graphics chip. Use it from one thread only. */
class FrameRenderer(private val width: Int, private val height: Int) : AutoCloseable {
    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: android.opengl.EGLContext
    private val target: android.opengl.EGLSurface
    private val program: Int
    private val texture: SurfaceTexture
    private val callbacks = HandlerThread("frames").apply { start() }
    private val arrived = Semaphore(0)
    private val textureMatrix = FloatArray(16)
    private val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
    val surface: Surface

    init {
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "graphics could not start" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val wanted = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
        )
        EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, IntArray(1), 0)
        context = EGL14.eglCreateContext(
            display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        target = EGL14.eglCreatePbufferSurface(
            display, configs[0], intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE), 0,
        )
        check(EGL14.eglMakeCurrent(display, target, target, context)) { "graphics could not start" }
        program = GLES20.glCreateProgram().also { id ->
            GLES20.glAttachShader(id, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
            GLES20.glAttachShader(id, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
            GLES20.glLinkProgram(id)
        }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        for ((name, value) in listOf(
            GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR,
            GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE,
        )) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, name, value)
        texture = SurfaceTexture(ids[0])
        texture.setOnFrameAvailableListener({ arrived.release() }, Handler(callbacks.looper))
        surface = Surface(texture)
    }

    /** Waits for the frame the decoder just released and makes it current. */
    fun next() {
        if (!arrived.tryAcquire(3, TimeUnit.SECONDS)) throw IOException("the video decoder stopped responding")
        texture.updateTexImage()
        texture.getTransformMatrix(textureMatrix)
    }

    fun draw(placement: Matrix, sourceWidth: Int, sourceHeight: Int, background: Int, brightness: Float, into: Bitmap) {
        val w = sourceWidth.toFloat()
        val h = sourceHeight.toFloat()
        val corners = floatArrayOf(0f, 0f, w, 0f, 0f, h, w, h)
        placement.mapPoints(corners)
        // Left upside down on purpose, because glReadPixels starts from the bottom row.
        for (i in corners.indices step 2) {
            corners[i] = corners[i] / width * 2 - 1
            corners[i + 1] = corners[i + 1] / height * 2 - 1
        }
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(
            Color.red(background) / 255f * brightness, Color.green(background) / 255f * brightness, Color.blue(background) / 255f * brightness, 1f,
        )
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "matrix"), 1, false, textureMatrix, 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "brightness"), brightness)
        attribute("position", corners)
        attribute("corner", floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f))
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        pixels.rewind()
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        val error = GLES20.glGetError()
        if (error != GLES20.GL_NO_ERROR) throw IOException("graphics error $error")
        pixels.rewind()
        into.copyPixelsFromBuffer(pixels)
    }

    private fun attribute(name: String, values: FloatArray) {
        val location = GLES20.glGetAttribLocation(program, name)
        val buffer: FloatBuffer = ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(values)
        buffer.rewind()
        GLES20.glEnableVertexAttribArray(location)
        GLES20.glVertexAttribPointer(location, 2, GLES20.GL_FLOAT, false, 0, buffer)
    }

    private fun shader(type: Int, source: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, source)
        GLES20.glCompileShader(id)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { GLES20.glGetShaderInfoLog(id) }
        return id
    }

    override fun close() {
        surface.release()
        texture.release()
        callbacks.quit()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, target)
        EGL14.eglDestroyContext(display, context)
        // The display is shared with the app's own drawing, so it is not terminated here.
        EGL14.eglReleaseThread()
    }

    private companion object {
        const val VERTEX = """
            attribute vec2 position;
            attribute vec2 corner;
            uniform mat4 matrix;
            varying vec2 at;
            void main() {
                gl_Position = vec4(position, 0.0, 1.0);
                at = (matrix * vec4(corner, 0.0, 1.0)).xy;
            }
        """
        const val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES frame;
            uniform float brightness;
            varying vec2 at;
            void main() { gl_FragColor = vec4(texture2D(frame, at).rgb * brightness, 1.0); }
        """
    }
}
