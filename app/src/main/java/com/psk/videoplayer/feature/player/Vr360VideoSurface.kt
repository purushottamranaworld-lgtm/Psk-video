package com.psk.videoplayer.feature.player

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun Vr360VideoSurface(
    player: Player,
    stereoSplit: Boolean,
    isMirrored: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember { Vr360GlRenderer() }

    DisposableEffect(stereoSplit, isMirrored) {
        renderer.stereoSplit = stereoSplit
        renderer.isMirrored = isMirrored
        onDispose {}
    }

    val sensorManager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    DisposableEffect(sensorManager) {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var lastYawRad = 0f
        var lastPitchRad = 0f
        var hasBaseline = false
        val listener = object : SensorEventListener {
            private val rotMatrix = FloatArray(9)
            private val orient = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orient)
                if (!hasBaseline) {
                    lastYawRad = orient[0]
                    lastPitchRad = orient[1]
                    hasBaseline = true
                    return
                }
                val dYaw = Math.toDegrees((orient[0] - lastYawRad).toDouble()).toFloat()
                val dPitch = Math.toDegrees((orient[1] - lastPitchRad).toDouble()).toFloat()
                lastYawRad = orient[0]
                lastPitchRad = orient[1]
                if (kotlin.math.abs(dYaw) < 25f && kotlin.math.abs(dPitch) < 25f) {
                    renderer.addLookDelta(dYaw, dPitch * 0.6f)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    AndroidView(
        factory = { ctx ->
            AccessibleVrGlSurfaceView(ctx, renderer).apply {
                contentDescription = "360 degree video surface. Drag to look around."
                setEGLContextClientVersion(2)
                renderer.onSurfaceReady = { surface ->
                    post { player.setVideoSurface(surface) }
                }
                renderer.onFrameAvailableCallback = { requestRender() }
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            }
        },
        onRelease = { view ->
            player.clearVideoSurface()
            view.queueEvent { renderer.release() }
        },
        modifier = modifier
    )
}

private class AccessibleVrGlSurfaceView(
    context: Context,
    private val vrRenderer: Vr360GlRenderer
) : GLSurfaceView(context) {
    private var prevX = 0f
    private var prevY = 0f
    private var moved = false

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        return when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                prevX = ev.x
                prevY = ev.y
                moved = false
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - prevX
                val dy = ev.y - prevY
                if (kotlin.math.abs(dx) > 2f || kotlin.math.abs(dy) > 2f) {
                    moved = true
                }
                prevX = ev.x
                prevY = ev.y
                vrRenderer.addLookDelta(-dx * 0.22f, -dy * 0.22f)
                requestRender()
                true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    performClick()
                }
                true
            }
            else -> super.onTouchEvent(ev)
        }
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }
}

private class Vr360GlRenderer : GLSurfaceView.Renderer {
    @Volatile var stereoSplit: Boolean = false
    @Volatile var isMirrored: Boolean = false
    @Volatile private var yawDeg: Float = 0f
    @Volatile private var pitchDeg: Float = 0f

    var onSurfaceReady: ((Surface) -> Unit)? = null
    var onFrameAvailableCallback: (() -> Unit)? = null

    private var programId = 0
    private var oesTexId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var outputSurface: Surface? = null
    @Volatile private var frameDirty = false

    private var surfaceWidth = 1
    private var surfaceHeight = 1

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val stMatrix = FloatArray(16)

    private lateinit var vertexBuf: FloatBuffer
    private lateinit var uvBuf: FloatBuffer
    private lateinit var indexBuf: ShortBuffer
    private var indexCount = 0

    fun addLookDelta(dYaw: Float, dPitch: Float) {
        yawDeg = (yawDeg + dYaw) % 360f
        pitchDeg = (pitchDeg + dPitch).coerceIn(-85f, 85f)
        onFrameAvailableCallback?.invoke()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        buildSphereGeometry()
        val vs = compileShader(
            GLES20.GL_VERTEX_SHADER,
            """
            uniform mat4 uMvp;
            attribute vec4 aPos;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = uMvp * aPos;
                vTexCoord = aTexCoord;
            }
            """.trimIndent()
        )
        val fs = compileShader(
            GLES20.GL_FRAGMENT_SHADER,
            """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES uTex;
            uniform mat4 uStMatrix;
            uniform float uMirror;
            void main() {
                vec2 uv = vTexCoord;
                if (uMirror > 0.5) {
                    uv.x = 1.0 - uv.x;
                }
                vec4 transformed = uStMatrix * vec4(uv, 0.0, 1.0);
                gl_FragColor = texture2D(uTex, transformed.xy);
            }
            """.trimIndent()
        )
        programId = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vs)
            GLES20.glAttachShader(it, fs)
            GLES20.glLinkProgram(it)
        }

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        oesTexId = texIds[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        Matrix.setIdentityM(stMatrix, 0)
        val st = SurfaceTexture(oesTexId).apply {
            setOnFrameAvailableListener {
                frameDirty = true
                onFrameAvailableCallback?.invoke()
            }
        }
        surfaceTexture = st
        val surf = Surface(st)
        outputSurface = surf
        onSurfaceReady?.invoke(surf)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (frameDirty) {
            surfaceTexture?.updateTexImage()
            surfaceTexture?.getTransformMatrix(stMatrix)
            frameDirty = false
        }
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(programId)
        val posHandle = GLES20.glGetAttribLocation(programId, "aPos")
        val texHandle = GLES20.glGetAttribLocation(programId, "aTexCoord")
        val mvpHandle = GLES20.glGetUniformLocation(programId, "uMvp")
        val stHandle = GLES20.glGetUniformLocation(programId, "uStMatrix")
        val mirrorHandle = GLES20.glGetUniformLocation(programId, "uMirror")

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glUniformMatrix4fv(stHandle, 1, false, stMatrix, 0)
        GLES20.glUniform1f(mirrorHandle, if (isMirrored) 1f else 0f)

        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, vertexBuf)
        GLES20.glEnableVertexAttribArray(texHandle)
        GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 0, uvBuf)

        if (stereoSplit) {
            val halfW = (surfaceWidth / 2).coerceAtLeast(1)
            Matrix.perspectiveM(projMatrix, 0, 75f, halfW.toFloat() / surfaceHeight.toFloat(), 0.1f, 100f)
            GLES20.glViewport(0, 0, halfW, surfaceHeight)
            renderEye(mvpHandle, -0.04f)
            GLES20.glViewport(halfW, 0, surfaceWidth - halfW, surfaceHeight)
            renderEye(mvpHandle, 0.04f)
        } else {
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
            Matrix.perspectiveM(projMatrix, 0, 78f, surfaceWidth.toFloat() / surfaceHeight.toFloat(), 0.1f, 100f)
            renderEye(mvpHandle, 0f)
        }

        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(texHandle)
    }

    private fun renderEye(mvpHandle: Int, eyeOffsetX: Float) {
        Matrix.setIdentityM(viewMatrix, 0)
        Matrix.translateM(viewMatrix, 0, eyeOffsetX, 0f, 0f)
        Matrix.rotateM(viewMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(viewMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, indexBuf)
    }

    fun release() {
        runCatching { outputSurface?.release() }
        runCatching { surfaceTexture?.release() }
        outputSurface = null
        surfaceTexture = null
    }

    private fun buildSphereGeometry(latBands: Int = 36, lonBands: Int = 48) {
        val verts = FloatArray((latBands + 1) * (lonBands + 1) * 3)
        val uvs = FloatArray((latBands + 1) * (lonBands + 1) * 2)
        val inds = ShortArray(latBands * lonBands * 6)
        var vIdx = 0
        var tIdx = 0
        for (lat in 0..latBands) {
            val theta = lat * Math.PI / latBands
            val sinT = sin(theta).toFloat()
            val cosT = cos(theta).toFloat()
            for (lon in 0..lonBands) {
                val phi = lon * 2.0 * Math.PI / lonBands
                val sinP = sin(phi).toFloat()
                val cosP = cos(phi).toFloat()
                verts[vIdx++] = cosP * sinT * 10f
                verts[vIdx++] = cosT * 10f
                verts[vIdx++] = sinP * sinT * 10f
                uvs[tIdx++] = 1f - lon.toFloat() / lonBands.toFloat()
                uvs[tIdx++] = lat.toFloat() / latBands.toFloat()
            }
        }
        var iIdx = 0
        for (lat in 0 until latBands) {
            for (lon in 0 until lonBands) {
                val first = (lat * (lonBands + 1) + lon).toShort()
                val second = (first + lonBands + 1).toShort()
                inds[iIdx++] = first
                inds[iIdx++] = second
                inds[iIdx++] = (first + 1).toShort()
                inds[iIdx++] = second
                inds[iIdx++] = (second + 1).toShort()
                inds[iIdx++] = (first + 1).toShort()
            }
        }
        indexCount = inds.size
        vertexBuf = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(verts)
            position(0)
        }
        uvBuf = ByteBuffer.allocateDirect(uvs.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(uvs)
            position(0)
        }
        indexBuf = ByteBuffer.allocateDirect(inds.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(inds)
            position(0)
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }
}
