package com.inspect4d.planner

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.Log
import dji.open.pilot.client.manager.ServerState
import dji.sdk.keyvalue.key.FlightControllerKey
import dji.sdk.keyvalue.key.GimbalKey
import dji.v5.common.error.IDJIError
import dji.v5.common.register.DJISDKInitEvent
import dji.v5.common.register.InitSettings
import dji.v5.common.register.SDKLinKMode
import dji.v5.et.create
import dji.v5.et.listen
import dji.v5.manager.KeyManager
import dji.v5.manager.SDKManager
import dji.v5.manager.interfaces.SDKManagerCallback
import dji.v5.network.DJINetworkManager
import org.json.JSONObject

/**
 * Connection to the aircraft through DJI Mobile SDK v5.
 * Keeps the latest position, altitude and gimbal attitude, and tells the UI when they change.
 */
object DroneLink {
    private const val TAG = "Inspect4D"
    private val main = Handler(Looper.getMainLooper())
    private val holder = Any()

    @Volatile private var sdkState = "init"      // init | registered | error
    @Volatile private var sdkError: String? = null
    @Volatile private var connected = false
    @Volatile private var flying = false
    @Volatile private var lat = Double.NaN
    @Volatile private var lng = Double.NaN
    @Volatile private var alt = Double.NaN       // metres above the takeoff point
    @Volatile private var heading = Double.NaN
    @Volatile private var gYaw = Double.NaN      // gimbal yaw, degrees from north
    @Volatile private var gPitch = Double.NaN    // gimbal pitch, negative = down
    @Volatile private var gRoll = Double.NaN
    @Volatile private var sats = -1

    private var initDone = false
    private var listening = false

    /** Set by the activity while it is visible. Always called on the main thread. */
    var onChange: (() -> Unit)? = null

    private fun changed() {
        main.post { onChange?.invoke() }
    }

    fun init(app: Application) {
        try {
            SDKManager.getInstance().init(app, InitSettings(SDKLinKMode.LOCAL), object : SDKManagerCallback {
                override fun onInitProcess(event: DJISDKInitEvent, totalProcess: Int) {
                    if (event == DJISDKInitEvent.INITIALIZE_COMPLETE) {
                        initDone = true
                        SDKManager.getInstance().registerApp()
                    }
                }

                override fun onRegisterSuccess() {
                    sdkState = "registered"
                    sdkError = null
                    startListening()
                    changed()
                }

                override fun onRegisterFailure(error: IDJIError) {
                    Log.e(TAG, "DJI registration failed: $error")
                    sdkState = "error"
                    sdkError = error.toString()
                    changed()
                }

                override fun onProductConnect(productId: Int) {
                    changed()
                }

                override fun onProductDisconnect(productId: Int) {
                    connected = false
                    changed()
                }

                override fun onProductChanged(productId: Int) {
                    changed()
                }

                override fun onRemoteServerStateUpdated(serverState: ServerState) {}

                override fun onRemoteServerCompatibleError(error: IDJIError) {}

                @Deprecated("SDK callback")
                override fun onDatabaseDownloadProgress(current: Long, total: Long) {}
            })

            // Retry registration once the controller gets internet
            DJINetworkManager.getInstance().addNetworkStatusListener { isAvailable ->
                if (initDone && isAvailable && !SDKManager.getInstance().isRegistered) {
                    SDKManager.getInstance().registerApp()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "DJI SDK init failed", t)
            sdkState = "error"
            sdkError = t.message ?: t.javaClass.simpleName
        }
    }

    private fun startListening() {
        if (listening) return
        listening = true
        FlightControllerKey.KeyConnection.create().listen(holder) { v ->
            connected = v == true
            changed()
        }
        FlightControllerKey.KeyIsFlying.create().listen(holder) { v ->
            flying = v == true
            changed()
        }
        FlightControllerKey.KeyAircraftLocation3D.create().listen(holder) { loc ->
            if (loc != null) {
                lat = loc.latitude ?: Double.NaN
                lng = loc.longitude ?: Double.NaN
            }
            changed()
        }
        FlightControllerKey.KeyAltitude.create().listen(holder) { v ->
            alt = v ?: Double.NaN
            changed()
        }
        FlightControllerKey.KeyCompassHeading.create().listen(holder) { v ->
            heading = v ?: Double.NaN
            changed()
        }
        FlightControllerKey.KeyGPSSatelliteCount.create().listen(holder) { v ->
            sats = v ?: -1
            changed()
        }
        GimbalKey.KeyGimbalAttitude.create().listen(holder) { a ->
            if (a != null) {
                gPitch = a.pitch ?: Double.NaN
                gRoll = a.roll ?: Double.NaN
                gYaw = a.yaw ?: Double.NaN
            }
            changed()
        }
    }

    fun stop() {
        KeyManager.getInstance().cancelListen(holder)
        listening = false
    }

    /** Snapshot for the planner page (window.onDrone). */
    fun toJson(): String {
        val o = JSONObject()
        o.put("sdk", sdkState)
        sdkError?.let { o.put("err", it) }
        o.put("conn", connected)
        o.put("flying", flying)
        fun num(key: String, v: Double) {
            if (v.isFinite()) o.put(key, v)
        }
        num("lat", lat)
        num("lng", lng)
        num("alt", alt)
        num("heading", heading)
        num("gyaw", gYaw)
        num("gpitch", gPitch)
        num("groll", gRoll)
        if (sats >= 0) o.put("sats", sats)
        return o.toString()
    }
}
