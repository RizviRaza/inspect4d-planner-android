package com.inspect4d.planner

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import dji.sdk.keyvalue.value.common.ComponentIndexType
import dji.v5.manager.datacenter.MediaDataCenter
import dji.v5.manager.datacenter.camera.StreamInfo
import dji.v5.manager.interfaces.ICameraStreamManager

/**
 * Live camera video shown behind the (transparent) planner page for the AR view.
 * The page tells us where the video should sit; we report the stream's real size back.
 */
class ArVideo(context: Context, private val onVideoSize: (Int, Int) -> Unit) : SurfaceHolder.Callback {

    private val main = Handler(Looper.getMainLooper())
    private var surface: Surface? = null
    private var lastW = 0
    private var lastH = 0
    private var listening = false

    val view: SurfaceView = SurfaceView(context).apply {
        visibility = View.GONE
        holder.addCallback(this@ArVideo)
    }

    private val streams: ICameraStreamManager?
        get() = try {
            MediaDataCenter.getInstance().cameraStreamManager
        } catch (t: Throwable) {
            null
        }

    private val sizeListener = object : ICameraStreamManager.ReceiveStreamListener {
        override fun onReceiveStream(data: ByteArray, offset: Int, length: Int, info: StreamInfo) {
            val w = info.width
            val h = info.height
            if (w > 0 && h > 0 && (w != lastW || h != lastH)) {
                lastW = w
                lastH = h
                main.post { onVideoSize(w, h) }
            }
        }
    }

    fun show(on: Boolean) {
        view.visibility = if (on) View.VISIBLE else View.GONE
        try {
            if (on && !listening) {
                streams?.addReceiveStreamListener(ComponentIndexType.LEFT_OR_MAIN, sizeListener)
                listening = true
            } else if (!on && listening) {
                streams?.removeReceiveStreamListener(sizeListener)
                listening = false
            }
        } catch (t: Throwable) {
            Log.w("Inspect4D", "Stream listener", t)
        }
        if (on && lastW > 0) onVideoSize(lastW, lastH)
    }

    /** Position in physical pixels, relative to the activity content. */
    fun setRect(left: Int, top: Int, width: Int, height: Int) {
        val lp = FrameLayout.LayoutParams(width.coerceAtLeast(1), height.coerceAtLeast(1))
        lp.leftMargin = left
        lp.topMargin = top
        view.layoutParams = lp
    }

    override fun surfaceCreated(holder: SurfaceHolder) {}

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surface = holder.surface
        try {
            streams?.putCameraStreamSurface(
                ComponentIndexType.LEFT_OR_MAIN, holder.surface, width, height,
                ICameraStreamManager.ScaleType.CENTER_INSIDE
            )
        } catch (t: Throwable) {
            Log.w("Inspect4D", "Video surface", t)
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surface?.let {
            try {
                streams?.removeCameraStreamSurface(it)
            } catch (_: Throwable) {
            }
        }
        surface = null
    }
}
