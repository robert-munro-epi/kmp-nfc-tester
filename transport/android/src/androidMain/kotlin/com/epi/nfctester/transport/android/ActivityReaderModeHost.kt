package com.epi.nfctester.transport.android

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import android.os.Build
import android.os.Bundle
import com.epi.nfctester.transport.LinkLost
import java.io.IOException

/**
 * Reader mode for one activity (03-transport.md section 4.1). Reader mode only works while the activity is
 * resumed, so the activity calls [onResume] and [onPause]; polling comes back on resume if a tap is expected.
 */
class ActivityReaderModeHost(private val activity: Activity) : ReaderModeHost {
    private val adapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)

    @Volatile private var onLink: ((IsoLink) -> Unit)? = null
    private var resumed = false
    private var readerOn = false
    @Volatile private var presenceCheckDelayMs = ReaderModeTransport.DEFAULT_PRESENCE_CHECK_MS
    @Volatile private var flags = FLAGS

    override val nfcEnabled: Boolean? get() = adapter?.isEnabled
    override val model: String = Build.MODEL.let { m ->
        if (m.startsWith(Build.MANUFACTURER, ignoreCase = true)) m else "${Build.MANUFACTURER} $m"
    }.replaceFirstChar { it.uppercase() }

    override fun enable(onLink: (IsoLink) -> Unit) {
        this.onLink = onLink
        activity.runOnUiThread(::apply)
    }

    override fun disable() {
        onLink = null
        activity.runOnUiThread(::apply)
    }

    override fun configure(presenceCheckDelayMs: Int, nfcAOnly: Boolean) {
        this.presenceCheckDelayMs = presenceCheckDelayMs
        flags = if (nfcAOnly) FLAGS and NfcAdapter.FLAG_READER_NFC_B.inv() else FLAGS
        activity.runOnUiThread {
            if (readerOn) {
                adapter?.disableReaderMode(activity)
                readerOn = false
            }
            apply()
        }
    }

    fun onResume() {
        resumed = true
        apply()
    }

    fun onPause() {
        resumed = false
        apply()
    }

    /** Main thread only. */
    private fun apply() {
        val a = adapter ?: return
        val want = resumed && onLink != null
        if (want && !readerOn) {
            val extras = Bundle().apply { putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, presenceCheckDelayMs) }
            a.enableReaderMode(activity, ::discovered, flags, extras)
            readerOn = true
        } else if (!want && readerOn) {
            a.disableReaderMode(activity)
            readerOn = false
        }
    }

    /** Binder thread. */
    private fun discovered(tag: Tag) {
        val iso = IsoDep.get(tag) ?: return
        // Every tag call can throw SecurityException once the tag is out of date, so read everything now.
        val link = try {
            iso.connect()
            iso.timeout = TIMEOUT_MS
            IsoDepLink(iso, iso.historicalBytes ?: iso.hiLayerResponse, iso.maxTransceiveLength)
        } catch (_: IOException) {
            runCatching { iso.close() }
            return
        } catch (_: SecurityException) {
            return
        }
        val sink = onLink
        if (sink == null) link.close() else sink(link)
    }

    private class IsoDepLink(
        private val iso: IsoDep,
        override val atr: ByteArray?,
        override val maxTransceiveLength: Int,
    ) : IsoLink {
        override val isConnected: Boolean get() = runCatching { iso.isConnected }.getOrDefault(false)

        override fun transceive(apdu: ByteArray): ByteArray = try {
            iso.transceive(apdu)
        } catch (e: TagLostException) {
            throw LinkLost("The phone left (tag lost)", e)
        } catch (e: IOException) {
            throw LinkLost(e.message ?: "NFC input/output error", e)
        } catch (e: SecurityException) {
            // Thrown when the tag object is out of date (the phone was found again).
            throw LinkLost(e.message ?: "The tag is out of date", e)
        }

        override fun close() {
            runCatching { iso.close() }
        }
    }

    private companion object {
        const val FLAGS = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        const val TIMEOUT_MS = 5000
    }
}
