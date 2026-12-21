package com.epi.nfctester.transport.pcsc

import javax.smartcardio.Card
import javax.smartcardio.CardException
import javax.smartcardio.CardTerminal
import javax.smartcardio.TerminalFactory
import java.nio.ByteBuffer

/** The PC/SC calls the transport needs. A seam so reader rules can be tested without hardware. Not thread safe. */
interface PcscApi {
    /** Throws [PcscUnavailable] when the smart card service cannot be reached. */
    fun readerNames(): List<String>

    /** `connect("*")`. Null when no card or phone is on the reader. */
    fun connect(reader: String): PcscCard?

    /** Null when the reader cannot tell. */
    fun isCardPresent(reader: String): Boolean?

    /** Drops the PC/SC context so the next call opens a new one (after the smart card service restarted). */
    fun reset() {}
}

interface PcscCard {
    val atr: ByteArray

    /** Raw APDU in, data plus SW1 SW2 out. Throws [PcscCardGone]. */
    fun transmit(apdu: ByteArray): ByteArray

    /** SCardControl. Throws [PcscCardGone]. */
    fun control(code: Int, command: ByteArray): ByteArray

    /** [reset]: power the card down (SCARD_RESET_CARD), so the reader activates the phone again on the next connect. */
    fun disconnect(reset: Boolean = false)
}

class PcscUnavailable(message: String, cause: Throwable? = null) : Exception(message, cause)

class PcscCardGone(message: String, cause: Throwable? = null) : Exception(message, cause)

/** `SCARD_CTL_CODE`: pcsc-lite and macOS use `0x42000000 + code`, Windows `0x00310000 + code * 4` (03 section 3.3). */
fun scardCtlCode(code: Int, os: String = System.getProperty("os.name").orEmpty()): Int =
    if (os.startsWith("Windows")) 0x00310000 + code * 4 else 0x42000000 + code

/** `javax.smartcardio`. GET RESPONSE handling is left to the scenario (set the `t0GetResponse` and `t1GetResponse` properties to false). */
class SmartcardIoApi : PcscApi {
    private var factory: TerminalFactory? = null

    private fun terminals() = (factory ?: TerminalFactory.getDefault().also { factory = it }).terminals()

    override fun readerNames(): List<String> = try {
        terminals().list().map { it.name }
    } catch (e: CardException) {
        // A stale PC/SC context after unplug or service restart.
        reset()
        try {
            terminals().list().map { it.name }
        } catch (again: Exception) {
            if (again.isNoReaders()) emptyList() else throw PcscUnavailable(again.message ?: again.toString(), again)
        }
    } catch (e: Exception) {
        throw PcscUnavailable(e.message ?: e.toString(), e)
    }

    /**
     * The JDK keeps one PC/SC context for the whole process (`PCSCTerminals.contextId`, static) and never renews it,
     * so a new [TerminalFactory] alone reuses the dead context. Clearing the field makes the next factory establish a
     * new one. Needs `--add-opens java.smartcardio/sun.security.smartcardio=ALL-UNNAMED`; without it only the factory
     * is renewed.
     */
    override fun reset() {
        runCatching {
            Class.forName("sun.security.smartcardio.PCSCTerminals").getDeclaredField("contextId").apply {
                isAccessible = true
                setLong(null, 0L)
            }
        }
        factory = runCatching { TerminalFactory.getInstance("PC/SC", null) }.getOrNull()
    }

    private fun terminal(name: String): CardTerminal? = runCatching { terminals().getTerminal(name) }.getOrNull()

    override fun connect(reader: String): PcscCard? {
        val terminal = terminal(reader) ?: return null
        return try {
            SmartcardIoCard(terminal.connect("*"))
        } catch (_: CardException) {
            null
        }
    }

    override fun isCardPresent(reader: String): Boolean? = try {
        terminal(reader)?.isCardPresent
    } catch (_: CardException) {
        null
    }

    private fun Exception.isNoReaders() = generateSequence<Throwable>(this) { it.cause }.any { "SCARD_E_NO_READERS_AVAILABLE" in (it.message ?: "") }
}

private class SmartcardIoCard(private val card: Card) : PcscCard {
    override val atr: ByteArray = card.atr.bytes

    override fun transmit(apdu: ByteArray): ByteArray = try {
        val out = ByteBuffer.allocate(65538)
        val n = card.basicChannel.transmit(ByteBuffer.wrap(apdu), out)
        out.array().copyOf(n)
    } catch (e: Exception) {
        // Otherwise the JDK hands the same dead Card back on the next connect.
        disconnect(reset = true)
        throw PcscCardGone(e.message ?: e.toString(), e)
    }

    override fun control(code: Int, command: ByteArray): ByteArray = try {
        card.transmitControlCommand(code, command)
    } catch (e: Exception) {
        throw PcscCardGone(e.message ?: e.toString(), e)
    }

    override fun disconnect(reset: Boolean) {
        runCatching { card.disconnect(reset) }
    }
}
