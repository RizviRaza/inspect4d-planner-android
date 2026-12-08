package com.inspect4d.planner

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.util.Log
import dji.open.pilot.client.manager.ServerState
import dji.sdk.keyvalue.key.BatteryKey
import dji.sdk.keyvalue.key.FlightControllerKey
import dji.v5.common.error.IDJIError
import dji.v5.common.register.DJISDKInitEvent
import dji.v5.common.register.InitSettings
import dji.v5.common.register.SDKLinKMode
import dji.v5.et.create
import dji.v5.et.listen
import dji.v5.manager.SDKManager
import dji.v5.manager.interfaces.SDKManagerCallback
import dji.v5.network.DJINetworkManager
import org.json.JSONObject

/**
 * Connection to the aircraft through DJI Mobile SDK v5. Started only when the user taps "Connect drone".
 * Keeps the latest position and altitude above takeoff, used to record the orbit center and height.
 */
object DroneLink {
    private const val TAG = "Inspect4D"
    private val main = Handler(Looper.getMainLooper())
    private val holder = Any()

    @Volatile private var sdkState = "idle"        // idle | starting | registered | error
    @Volatile private var sdkError: String? = null
    @Volatile private var connected = false
    @Volatile private var flying = false
    @Volatile private var lat = Double.NaN
    @Volatile private var lng = Double.NaN
    @Volatile private var alt = Double.NaN         // metres above the takeoff point
    @Volatile private var sats = -1
    @Volatile private var battery = -1           // percent
    @Volatile private var flightMode = ""

    private var started = false
    private var initDone = false
    private var listening = false

    /** Set by the activity while it is visible. Always called on the main thread. */
    var onChange: (() -> Unit)? = null

    private fun changed() {
        main.post { onChange?.invoke() }
    }

    /** For MissionLink: tell the page something changed. */
    fun notifyChanged() = changed()

    fun isConnected(): Boolean = sdkState == "registered" && connected

    private fun fail(message: String) {
        sdkState = "error"
        sdkError = message
        changed()
    }

    fun start(app: Application) {
        if (started) return
        if (!SdkGuard.helperLoaded) {
            fail(SdkGuard.problem ?: "The DJI SDK isn't loaded.")
            return
        }
        if (BuildConfig.DJI_KEY_SET != "yes") {
            fail("This build has no DJI app key. Add it on GitHub as the DJI_API_KEY secret and rebuild.")
            return
        }
        started = true
        sdkState = "starting"
        changed()
        try {
            SDKManager.getInstance().init(app, InitSettings(SDKLinKMode.LOCAL), object : SDKManagerCallback {
                override fun onInitProcess(event: DJISDKInitEvent, totalProcess: Int) {
                    if (event == DJISDKInitEvent.INITIALIZE_COMPLETE) {
                        initDone = true
                        safely("register") { SDKManager.getInstance().registerApp() }
                    }
                }

                override fun onRegisterSuccess() {
                    sdkState = "registered"
                    sdkError = null
                    startListening()
                    safely("missions") { MissionLink.startListening() }
                    changed()
                }

                override fun onRegisterFailure(error: IDJIError) {
                    Log.e(TAG, "DJI registration failed: $error")
                    fail("DJI registration failed: $error. Check the app key, and connect the controller to the internet the first time.")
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
                    safely("re-register") { SDKManager.getInstance().registerApp() }
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "DJI SDK init failed", t)
            fail("The DJI SDK failed to start: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /** Called when the SDK throws on one of its own threads (see CrashLog). */
    fun sdkFailed(error: Throwable) {
        fail("The DJI SDK hit an error and drone features were turned off: ${error.javaClass.simpleName}: ${error.message}. Map Plan still works.")
    }

    private fun safely(what: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(TAG, "DJI SDK: $what failed", t)
        }
    }

    private fun startListening() {
        if (listening) return
        listening = true
        safely("connection") {
            FlightControllerKey.KeyConnection.create().listen(holder) { v ->
                connected = v == true
                changed()
            }
        }
        safely("flying") {
            FlightControllerKey.KeyIsFlying.create().listen(holder) { v ->
                flying = v == true
                changed()
            }
        }
        safely("location") {
            FlightControllerKey.KeyAircraftLocation3D.create().listen(holder) { loc ->
                if (loc != null) {
                    lat = loc.latitude ?: Double.NaN
                    lng = loc.longitude ?: Double.NaN
                }
                changed()
            }
        }
        safely("altitude") {
            FlightControllerKey.KeyAltitude.create().listen(holder) { v ->
                alt = v ?: Double.NaN
                changed()
            }
        }
        safely("battery") {
            BatteryKey.KeyChargeRemainingInPercent.create().listen(holder) { v ->
                battery = v ?: -1
                changed()
            }
        }
        safely("flight mode") {
            FlightControllerKey.KeyFlightMode.create().listen(holder) { v ->
                flightMode = v?.name ?: ""
                changed()
            }
        }
        safely("satellites") {
            FlightControllerKey.KeyGPSSatelliteCount.create().listen(holder) { v ->
                sats = v ?: -1
                changed()
            }
        }
    }

    /** Snapshot for the planner page (window.onDrone). */
    fun toJson(): String {
        val o = JSONObject()
        o.put("sdk", sdkState)
        sdkError?.let { o.put("err", it) }
        if (sdkState == "idle") SdkGuard.problem?.let { o.put("err", it) }
        o.put("conn", connected)
        o.put("flying", flying)
        fun num(key: String, v: Double) {
            if (v.isFinite()) o.put(key, v)
        }
        num("lat", lat)
        num("lng", lng)
        num("alt", alt)
        if (sats >= 0) o.put("sats", sats)
        if (battery >= 0) o.put("battery", battery)
        if (flightMode.isNotEmpty()) o.put("mode", flightMode)
        try { MissionLink.putJson(o) } catch (_: Throwable) {}
        return o.toString()
    }
}
