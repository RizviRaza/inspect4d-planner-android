package com.inspect4d.planner

import android.util.Log
import dji.sdk.keyvalue.key.FlightControllerKey
import dji.v5.common.callback.CommonCallbacks
import dji.v5.common.error.IDJIError
import dji.v5.et.action
import dji.v5.et.create
import dji.v5.manager.aircraft.waypoint3.WaylineExecutingInfoListener
import dji.v5.manager.aircraft.waypoint3.WaypointMissionExecuteStateListener
import dji.v5.manager.aircraft.waypoint3.WaypointMissionManager
import dji.v5.manager.aircraft.waypoint3.model.WaylineExecutingInfo
import org.json.JSONObject
import java.io.File

/**
 * Runs the planned mission from this app: upload the KMZ to the drone, then start, pause, resume, stop,
 * or send it home. Uses DJI Mobile SDK v5's waypoint mission manager, as in DJI's own samples.
 */
object MissionLink {
    private const val TAG = "Inspect4D"
    /** One fixed name, so each upload replaces the previous mission on the drone. */
    const val MISSION_NAME = "Inspect4D_mission"

    @Volatile private var state = "NONE"        // WaypointMissionExecuteState name, or NONE before any update
    @Volatile private var busy = ""             // the command in progress, e.g. "upload"
    @Volatile private var uploadProgress = -1.0
    @Volatile private var waypoint = -1         // index of the waypoint being flown
    @Volatile private var uploadedPath: String? = null
    @Volatile private var uploadedKey: String? = null   // which plan was uploaded, so the page can spot edits
    @Volatile private var message: String? = null
    @Volatile private var messageIsError = false

    private var listening = false

    private val manager get() = WaypointMissionManager.getInstance()

    private fun report(text: String?, error: Boolean = false) {
        message = text
        messageIsError = error
        DroneLink.notifyChanged()
    }

    private fun describe(error: IDJIError): String =
        error.description()?.takeIf { it.isNotBlank() } ?: error.errorCode() ?: error.toString()

    /** Call once the SDK is registered. */
    fun startListening() {
        if (listening) return
        try {
            manager.addWaypointMissionExecuteStateListener(WaypointMissionExecuteStateListener { s ->
                state = s?.name ?: "UNKNOWN"
                if (state == "FINISHED") waypoint = -1
                DroneLink.notifyChanged()
            })
            manager.addWaylineExecutingInfoListener(object : WaylineExecutingInfoListener {
                override fun onWaylineExecutingInfoUpdate(excutingWaylineInfo: WaylineExecutingInfo) {
                    waypoint = excutingWaylineInfo.currentWaypointIndex
                    DroneLink.notifyChanged()
                }

                override fun onWaylineExecutingInterruptReasonUpdate(error: IDJIError?) {
                    if (error != null) report("The mission was interrupted: ${describe(error)}", true)
                }
            })
            listening = true
        } catch (t: Throwable) {
            Log.e(TAG, "Mission listeners failed", t)
            report("Mission status isn't available: ${t.message}", true)
        }
    }

    /** Saves the KMZ from the page and pushes it to the aircraft. */
    fun upload(dir: File, kmz: ByteArray, planKey: String) {
        if (busy.isNotEmpty()) return
        startListening()
        val file = File(dir, "$MISSION_NAME.kmz")
        try {
            dir.mkdirs()
            file.writeBytes(kmz)
        } catch (t: Throwable) {
            report("Couldn't save the mission file: ${t.message}", true)
            return
        }
        busy = "upload"
        uploadProgress = 0.0
        report("Uploading the mission to the drone…")
        try {
            manager.pushKMZFileToAircraft(file.path, object : CommonCallbacks.CompletionCallbackWithProgress<Double> {
                override fun onProgressUpdate(progress: Double) {
                    uploadProgress = progress
                    DroneLink.notifyChanged()
                }

                override fun onSuccess() {
                    busy = ""
                    uploadProgress = -1.0
                    uploadedPath = file.path
                    uploadedKey = planKey
                    report("Mission uploaded. Check the route, then tap Start.")
                }

                override fun onFailure(error: IDJIError) {
                    busy = ""
                    uploadProgress = -1.0
                    report("Upload failed: ${describe(error)}", true)
                }
            })
        } catch (t: Throwable) {
            busy = ""
            uploadProgress = -1.0
            report("Upload failed: ${t.message}", true)
        }
    }

    private fun command(name: String, done: String, run: (CommonCallbacks.CompletionCallback) -> Unit) {
        if (busy.isNotEmpty()) return
        busy = name
        DroneLink.notifyChanged()
        val callback = object : CommonCallbacks.CompletionCallback {
            override fun onSuccess() {
                busy = ""
                report(done)
            }

            override fun onFailure(error: IDJIError) {
                busy = ""
                report("${name.replaceFirstChar { it.uppercase() }} failed: ${describe(error)}", true)
            }
        }
        try {
            run(callback)
        } catch (t: Throwable) {
            busy = ""
            report("${name.replaceFirstChar { it.uppercase() }} failed: ${t.message}", true)
        }
    }

    fun start() {
        val path = uploadedPath
        if (path == null) {
            report("Upload the mission first.", true)
            return
        }
        command("start", "Mission started.") { cb ->
            val ids = try { manager.getAvailableWaylineIDs(path) } catch (_: Throwable) { null }
            if (ids.isNullOrEmpty()) manager.startMission(MISSION_NAME, cb) else manager.startMission(MISSION_NAME, ids, cb)
        }
    }

    fun pause() = command("pause", "Mission paused. The drone is hovering.") { cb -> manager.pauseMission(cb) }

    fun resume() = command("resume", "Mission resumed.") { cb -> manager.resumeMission(cb) }

    fun stop() = command("stop", "Mission stopped. The drone is hovering; fly it manually or tap Return home.") { cb ->
        manager.stopMission(MISSION_NAME, cb)
    }

    fun goHome() {
        if (busy.isNotEmpty()) return
        busy = "return home"
        DroneLink.notifyChanged()
        try {
            FlightControllerKey.KeyStartGoHome.create().action({
                busy = ""
                report("Returning home.")
            }, { error: IDJIError ->
                busy = ""
                report("Return home failed: ${describe(error)}", true)
            })
        } catch (t: Throwable) {
            busy = ""
            report("Return home failed: ${t.message}", true)
        }
    }

    fun putJson(o: JSONObject) {
        val m = JSONObject()
        m.put("state", state)
        m.put("busy", busy)
        if (uploadProgress >= 0) m.put("progress", uploadProgress)
        if (waypoint >= 0) m.put("wp", waypoint)
        m.put("uploaded", uploadedPath != null)
        uploadedKey?.let { m.put("key", it) }
        message?.let {
            m.put("msg", it)
            m.put("err", messageIsError)
        }
        o.put("mission", m)
    }
}
