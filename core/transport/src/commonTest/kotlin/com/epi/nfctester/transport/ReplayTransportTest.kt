package com.epi.nfctester.transport

import com.epi.nfctester.emv.hexToBytes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ReplayTransportTest {
    private fun exchange(command: String, response: String) =
        RecordedExchange(command.hexToBytes(), ApduResponse.fromBytes(response.hexToBytes(), 100.milliseconds))

    @Test
    fun answersInOrderIgnoringTerminalDataInGpo() = runTest {
        val replay = ReplayTransport(
            listOf(
                exchange("80A80000048302112200", "771182020B809000"),
                exchange("80A80000048302112200", "6985"),
            ),
        )
        val session = replay.awaitCard(1.seconds)
        assertEquals(0x9000, session.transmit("80A80000048302AABB00".hexToBytes()).sw)
        assertEquals(0x6985, session.transmit("80A80000048302CCDD00".hexToBytes()).sw)
        assertEquals(0x6985, session.transmit("80A80000048302CCDD00".hexToBytes()).sw)
    }

    @Test
    fun unknownCommandGives6F00WithNote() = runTest {
        val replay = ReplayTransport(listOf(exchange("00A404000E325041592E5359532E444446303100", "6F009000")))
        val session = replay.awaitCard(1.seconds)
        assertEquals(0x6F00, session.transmit("00B2011400".hexToBytes()).sw)
        assertEquals(listOf("No recorded answer for 00 B2 01 14 00"), replay.notes)
    }
}
