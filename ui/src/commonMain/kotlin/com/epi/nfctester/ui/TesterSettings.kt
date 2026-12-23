package com.epi.nfctester.ui

import androidx.compose.runtime.snapshotFlow
import com.epi.nfctester.trace.RunMode
import com.russhwolf.settings.Settings

/**
 * Tester choices kept between app starts (06-ui-ux.md section 2.15): session details, reader, run mode, snapshot
 * settings, the camera phone address, Compare's "hide changing values", the console history and the recent glossary terms.
 */
internal class TesterSettings(private val s: Settings) {

    /** Everything kept, read from the controller; a change in any of it is written. */
    data class Kept(
        val details: SessionDetails,
        val transport: String,
        val mode: RunMode,
        val breakOnDeviation: Boolean,
        val choice: SnapshotChoice,
        val atEnd: Boolean,
        val eachStep: Boolean,
        val afterLift: Int,
        val afterLiftSeconds: Int,
        val size: SnapshotSize,
        val cameraTaps: Boolean,
        val phoneLog: Boolean,
        val walletAppId: String,
        val snapshotDevice: String?,
        val snapshotCamera: String?,
        val cameraAddress: String,
        val hideChanging: Boolean,
        val history: List<String>,
        val glossaryRecent: List<String>,
    )

    fun load(c: TesterController) {
        c.details = SessionDetails(
            tester = s.getString(TESTER, ""),
            phone = s.getString(PHONE, ""),
            phoneOs = s.getString(PHONE_OS, ""),
            appBuild = s.getString(APP_BUILD, ""),
            environment = s.getString(ENVIRONMENT, ""),
        )
        s.getStringOrNull(TRANSPORT)?.let(c::chooseTransport)
        s.getStringOrNull(MODE)?.let { n -> RunMode.entries.firstOrNull { it.name == n } }?.let { c.mode = it }
        c.breakOnDeviation = s.getBoolean(BREAK_ON_DEVIATION, c.breakOnDeviation)
        val d = c.snapshotChoice
        c.snapshotChoice = SnapshotChoice(
            state = s.getBoolean(KEEP_STATE, d.state),
            testerApp = s.getBoolean(KEEP_TESTER, d.testerApp),
            phone = s.getBoolean(KEEP_PHONE, d.phone),
            camera = s.getBoolean(KEEP_CAMERA, d.camera),
        )
        c.snapshotAtEnd = s.getBoolean(AT_END, c.snapshotAtEnd)
        c.snapshotEachStep = s.getBoolean(EACH_STEP, c.snapshotEachStep)
        c.snapshotsAfterLift = s.getInt(AFTER_LIFT, c.snapshotsAfterLift)
        c.afterLiftSeconds = s.getInt(AFTER_LIFT_SECONDS, c.afterLiftSeconds)
        s.getStringOrNull(SIZE)?.let { n -> SnapshotSize.entries.firstOrNull { it.name == n } }?.let { c.snapshotSize = it }
        c.cameraTaps = s.getBoolean(CAMERA_TAPS, c.cameraTaps)
        c.phoneLog = s.getBoolean(PHONE_LOG, c.phoneLog)
        s.getStringOrNull(WALLET_APP_ID)?.let { c.walletAppId = it }
        c.snapshotDevice = s.getStringOrNull(SNAPSHOT_DEVICE)
        c.snapshotCamera = s.getStringOrNull(SNAPSHOT_CAMERA)
        s.getStringOrNull(CAMERA_ADDRESS)?.let { c.cameraAddress = it }
        c.hideChanging = s.getBoolean(HIDE_CHANGING, c.hideChanging)
        s.getStringOrNull(HISTORY)?.let { h -> c.history.addAll(h.split('\n').filter { it.isNotBlank() }) }
        s.getStringOrNull(GLOSSARY_RECENT)?.let { h -> c.glossaryRecent.addAll(h.split('\n').filter { it.isNotBlank() }) }
    }

    fun read(c: TesterController) = Kept(
        c.details, c.transportOption.id, c.mode, c.breakOnDeviation, c.snapshotChoice, c.snapshotAtEnd, c.snapshotEachStep,
        c.snapshotsAfterLift, c.afterLiftSeconds, c.snapshotSize, c.cameraTaps, c.phoneLog, c.walletAppId, c.snapshotDevice, c.snapshotCamera,
        c.cameraAddress, c.hideChanging, c.history.takeLast(HISTORY_SIZE), c.glossaryRecent.toList(),
    )

    fun write(k: Kept) {
        s.putString(TESTER, k.details.tester)
        s.putString(PHONE, k.details.phone)
        s.putString(PHONE_OS, k.details.phoneOs)
        s.putString(APP_BUILD, k.details.appBuild)
        s.putString(ENVIRONMENT, k.details.environment)
        s.putString(TRANSPORT, k.transport)
        s.putString(MODE, k.mode.name)
        s.putBoolean(BREAK_ON_DEVIATION, k.breakOnDeviation)
        s.putBoolean(KEEP_STATE, k.choice.state)
        s.putBoolean(KEEP_TESTER, k.choice.testerApp)
        s.putBoolean(KEEP_PHONE, k.choice.phone)
        s.putBoolean(KEEP_CAMERA, k.choice.camera)
        s.putBoolean(AT_END, k.atEnd)
        s.putBoolean(EACH_STEP, k.eachStep)
        s.putInt(AFTER_LIFT, k.afterLift)
        s.putInt(AFTER_LIFT_SECONDS, k.afterLiftSeconds)
        s.putString(SIZE, k.size.name)
        s.putBoolean(CAMERA_TAPS, k.cameraTaps)
        s.putBoolean(PHONE_LOG, k.phoneLog)
        s.putString(WALLET_APP_ID, k.walletAppId)
        putOrRemove(SNAPSHOT_DEVICE, k.snapshotDevice)
        putOrRemove(SNAPSHOT_CAMERA, k.snapshotCamera)
        s.putString(CAMERA_ADDRESS, k.cameraAddress)
        s.putBoolean(HIDE_CHANGING, k.hideChanging)
        s.putString(HISTORY, k.history.joinToString("\n"))
        s.putString(GLOSSARY_RECENT, k.glossaryRecent.joinToString("\n"))
    }

    /** Writes whenever a kept value changes, until the scope ends. */
    suspend fun keepUpdated(c: TesterController) {
        snapshotFlow { read(c) }.collect { write(it) }
    }

    private fun putOrRemove(key: String, value: String?) = if (value == null) s.remove(key) else s.putString(key, value)

    private companion object {
        const val HISTORY_SIZE = 50
        const val TESTER = "session.tester"
        const val PHONE = "session.phone"
        const val PHONE_OS = "session.phoneOs"
        const val APP_BUILD = "session.appBuild"
        const val ENVIRONMENT = "session.environment"
        const val TRANSPORT = "reader.transport"
        const val MODE = "run.mode"
        const val BREAK_ON_DEVIATION = "run.breakOnDeviation"
        const val KEEP_STATE = "snapshot.keep.state"
        const val KEEP_TESTER = "snapshot.keep.testerApp"
        const val KEEP_PHONE = "snapshot.keep.phone"
        const val KEEP_CAMERA = "snapshot.keep.camera"
        const val AT_END = "snapshot.atEnd"
        const val EACH_STEP = "snapshot.eachStep"
        const val AFTER_LIFT = "snapshot.afterLift"
        const val AFTER_LIFT_SECONDS = "snapshot.afterLiftSeconds"
        const val SIZE = "snapshot.size"
        const val CAMERA_TAPS = "snapshot.cameraTaps"
        const val PHONE_LOG = "snapshot.phoneLog"
        const val WALLET_APP_ID = "snapshot.walletAppId"
        const val SNAPSHOT_DEVICE = "snapshot.device"
        const val SNAPSHOT_CAMERA = "snapshot.camera"
        const val CAMERA_ADDRESS = "camera.address"
        const val HIDE_CHANGING = "compare.hideChanging"
        const val HISTORY = "console.history"
        const val GLOSSARY_RECENT = "glossary.recent"
    }
}
