package com.epi.nfctester.transport.pcsc

import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.FieldControlRefused
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.TransportException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Hardware spike for a reader (03-transport.md section 3.4 checklist). Run with
 * `./gradlew :transport:pcsc:spike --console=plain`, optionally `-Preader="exact name"`.
 * Prints what happens; nothing is saved.
 */
fun main(args: Array<String>) = runBlocking {
    val api = SmartcardIoApi()
    val names = try {
        api.readerNames()
    } catch (e: PcscUnavailable) {
        println("Smart card service not available: ${e.message}")
        return@runBlocking
    }
    println("1. PC/SC readers:")
    names.forEach { println("   - '$it' -> profile ${ReaderProfile.forName(it)?.model ?: "not usable (SAM)"}") }
    val transport = PcscTransport(api, preferredReader = args.firstOrNull())
    val info = try {
        transport.open()
    } catch (e: TransportException) {
        println(e.message)
        return@runBlocking
    }
    println("   Using '${info.name}' (${info.model}), capabilities ${transport.capabilities}")

    val sel = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, 0x0E) + "2PAY.SYS.DDF01".encodeToByteArray() + byteArrayOf(0x00)

    prompt("2. DETECT: open the Epi wallet payment screen, hold the phone on the reader and keep it there.")
    val clock = TimeSource.Monotonic
    val session = transport.awaitCard(60.seconds) { r -> print("\r   waiting ${r.inWholeSeconds} s "); true }
    println()
    if (session == null) {
        println("   No phone detected within 60 s.")
        return@runBlocking
    }
    println("   Detected. ATR ${session.atr?.hex()}, firmware ${transport.info.value.firmware ?: "unknown"}")
    val r = runCatching { session.transmit(sel) }
    println("   SELECT PPSE -> ${r.getOrNull()?.let { "SW %04X in %d ms, %d bytes".format(it.sw, it.duration.inWholeMilliseconds, it.data.size) } ?: r.exceptionOrNull()}")

    println("3. SILENCE: keep the phone on the reader and do nothing. The reader stays quiet for 5 s...")
    val silent = clock.markNow()
    while (silent.elapsedNow() < 5.seconds) {
        print("\r   ${silent.elapsedNow().inWholeMilliseconds} ms present=${transport.isCardPresent()}   ")
        delay(250.milliseconds)
    }
    println()
    val after = runCatching { session.transmit(sel) }
    println("   SELECT PPSE after 5 s silence -> ${after.getOrNull()?.let { "SW %04X".format(it.sw) } ?: "failed: ${after.exceptionOrNull()?.message}"}")
    println("   (iPhones usually end the session after about 3 s of silence; Android phones vary. Note which phone you used.)")

    prompt("4. LIFT: take the phone off the reader.")
    val lift = clock.markNow()
    val removal = transport.awaitRemoval(10.seconds)
    println("   Removal: $removal, reported ${lift.elapsedNow().inWholeMilliseconds} ms after Enter")

    if (Capability.FIELD_CONTROL in transport.capabilities) {
        prompt("5. FIELD CYCLE: hold the phone on the reader again and keep it there. The reader turns its radio off for 1.5 s and back on.")
        val s2 = transport.awaitCard(60.seconds)
        if (s2 != null) {
            try {
                transport.setField(false, s2)
                delay(1500.milliseconds)
                transport.setField(true, s2)
                println("   Field cycle ok with ${transport.info.value.fieldMethod}")
                val stale = runCatching { s2.transmit(sel) }
                println("   First command on the old connection: ${stale.getOrNull()?.let { "SW %04X (not stale)".format(it.sw) } ?: "failed (stale: ${stale.exceptionOrNull()?.message})"}")
                // Like the runner (reconnect, else wait for the phone), but retried for 8 s so we see how long the phone needs.
                val again = clock.markNow()
                var current: com.epi.nfctester.transport.CardSession? = s2
                var attempt = 0
                while (again.elapsedNow() < 8.seconds) {
                    attempt++
                    current = current?.reconnect() ?: transport.awaitCard(1.seconds)
                    val at = again.elapsedNow().inWholeMilliseconds
                    if (current == null) {
                        println("   Attempt $attempt at $at ms: no phone")
                        continue
                    }
                    val res = runCatching { current.transmit(sel) }
                    println("   Attempt $attempt at $at ms: ${res.getOrNull()?.let { "SW %04X".format(it.sw) } ?: "failed (${res.exceptionOrNull()?.message})"}")
                    if (res.isSuccess) break
                    delay(250.milliseconds)
                }
            } catch (e: FieldControlRefused) {
                println("   Field control refused: ${e.message}")
            } catch (e: LinkLost) {
                println("   Link lost during the field cycle: ${e.message}")
            }
        }
    } else {
        println("5. Field control: not available for this profile. For the uTrust 3700 F, the escape command still needs to come from the Identiv manual.")
    }

    prompt("6. SEND UNTIL LIFT: hold the phone on the reader. After Enter the reader sends a command every 0.5 s; lift the phone after 2 or 3 s.")
    var s3 = transport.awaitCard(60.seconds)
    // Like the runner: the handle left over from step 5 can be stale, so reconnect once.
    if (s3 != null && runCatching { s3!!.transmit(sel) }.isFailure) {
        s3 = s3.reconnect() ?: transport.awaitCard(8.seconds)
    }
    if (s3 != null) {
        val t = clock.markNow()
        var sent = 0
        while (t.elapsedNow() < 15.seconds) {
            try {
                s3.transmit(sel)
                sent++
            } catch (_: TransportException) {
                println("   Lift detected by lost link after $sent commands and ${t.elapsedNow().inWholeMilliseconds} ms")
                break
            }
            delay(500.milliseconds)
        }
    }
    transport.close()
    println("Done. Paste this output into the spike notes (03-transport.md section 3.6).")
}

private fun prompt(text: String) {
    println(text)
    print("   Then press Enter. ")
    readlnOrNull()
}
