package id.my.f1zz.yaama.backend.adb

import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.engine.api.*
import java.io.*

internal const val APP = "id.my.f1zz.yaama"
internal const val AUTHORITY = "$APP.adb"
internal const val VERSION = AudioEngine.PROTOCOL_VERSION
// Protocol 1 requires enumeration, playback callbacks and revalidated gain requests.
// Per-player availability is determined separately on every snapshot.
internal const val REQUIRED = 1 or 2 or 4

internal object Protocol {
    private fun DataOutputStream.text(value: String?, limit: Int) {
        require(value == null || value.length <= limit)
        writeBoolean(value != null)
        if (value != null) writeUTF(value)
    }

    private fun DataInputStream.text(limit: Int): String? =
        if (readBoolean()) readUTF().also { require(it.length <= limit) } else null

    fun encode(players: List<PlayerSession>): ByteArray {
        require(players.size <= 256)
        val bytes = ByteArrayOutputStream()
        with(DataOutputStream(bytes)) {
            writeInt(players.size)
            for (p in players) {
                writeInt(p.playerId)
                writeInt(requireNotNull(p.pid))
                writeInt(requireNotNull(p.uid))
                text(p.owner?.packageName, 255)
                p.owner?.let { writeLong(it.userSerial) }
                writeByte(p.usage.ordinal)
                writeBoolean(p.active)
                writeByte(p.support.ordinal)
                writeInt(requireNotNull(p.playerType))
                text(p.label, 100)
            }
        }
        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray, single: Boolean = false): List<PlayerSession> {
        require(bytes.size <= if (single) 1152 else 256 * 1152)
        return with(DataInputStream(bytes.inputStream())) {
            val size = readInt()
            require(size in 0..256 && (!single || size == 1))
            List(size) {
                PlayerSession(readInt(), readInt(), readInt(), text(255)?.let { AppKey(it, readLong()) },
                    Usage.entries[readUnsignedByte()], readBoolean(), Support.entries[readUnsignedByte()],
                    readInt(), text(100))
            }.also { require(read() == -1) }
        }
    }
}
