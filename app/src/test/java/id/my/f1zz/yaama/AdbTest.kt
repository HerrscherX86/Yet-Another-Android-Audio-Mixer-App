package id.my.f1zz.yaama

import id.my.f1zz.yaama.backend.adb.*
import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.engine.api.*
import org.junit.Assert.*
import org.junit.Test

class AdbTest {
    private val player = PlayerSession(1, 123, 10123, AppKey("app.media", 5),
        Usage.MEDIA, true, Support.ELIGIBLE, 1, "Music")

    @Test fun identityRoundTripAndBounds() {
        val encoded = Protocol.encode(listOf(player))
        assertEquals(player, Protocol.decode(encoded, single = true).single())
        val many = listOf(player, player.copy(owner = null, label = null, support = Support.AMBIGUOUS))
        assertEquals(many, Protocol.decode(Protocol.encode(many)))
        assertThrows(IllegalArgumentException::class.java) { Protocol.decode(Protocol.encode(many), true) }
        assertThrows(IllegalArgumentException::class.java) { Protocol.decode(encoded + 1.toByte()) }
        assertThrows(IllegalArgumentException::class.java) { Protocol.decode(ByteArray(1153), true) }
        assertThrows(IllegalArgumentException::class.java) { Protocol.encode(List(257) { player }) }
        assertThrows(IllegalArgumentException::class.java) { Protocol.encode(listOf(player.copy(label = "a".repeat(101)))) }
    }

    @Test fun discoveryRequiresLocalAddressAndValidPort() {
        val phone = java.net.InetAddress.getByName("192.0.2.4")
        val other = java.net.InetAddress.getByName("192.0.2.5")
        val any = java.net.InetAddress.getByName("0.0.0.0")
        assertNull(localPort(40000, listOf(other), { true }) { it == phone })
        assertNull(localPort(40000, listOf(any), { true }) { true })
        assertNull(localPort(-1, listOf(phone), { true }) { true })
        assertNull(localPort(40000, listOf(phone), { false }) { true })
        assertEquals(40000, localPort(40000, listOf(other, phone), { true }) { it == phone })
        assertNotEquals(AdbService.CONNECT.type, AdbService.PAIR.type)
    }

    @Test fun setupRejectsInvalidInput() {
        assertTrue(validPort(65535))
        assertFalse(validPort(65536))
        assertFalse(validPort(22))
        assertTrue(validCode("001234"))
        assertFalse(validCode("12345"))
        assertFalse(validCode("12 456"))
        assertFalse(validCode("1234567"))
    }
}
