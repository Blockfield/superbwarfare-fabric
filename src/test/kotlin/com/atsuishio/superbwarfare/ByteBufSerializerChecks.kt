package com.atsuishio.superbwarfare

import com.atsuishio.superbwarfare.network.decodeFrom
import com.atsuishio.superbwarfare.network.encodeTo
import com.atsuishio.superbwarfare.network.message.send.DogTagFinishEditMessage
import com.atsuishio.superbwarfare.network.message.send.MeleeAttackMessage
import io.netty.buffer.Unpooled
import kotlinx.serialization.SerializationException
import net.minecraft.network.FriendlyByteBuf
import java.util.UUID

/** A client-sent collection length is a VarInt: forged huge counts must fail before kotlinx pre-allocates. */
fun byteBufSerializerChecks() {
    // Round trip stays intact for honest payloads, nested arrays included.
    val dogTag = DogTagFinishEditMessage(arrayOf(shortArrayOf(1, 2, 3), shortArrayOf(), shortArrayOf(4)), "name", true)
    val honest = FriendlyByteBuf(Unpooled.buffer())
    encodeTo(honest, dogTag)
    val back = decodeFrom<DogTagFinishEditMessage>(honest)
    check(back.colors.contentDeepEquals(dogTag.colors) && back.name == "name" && back.mainHand)
    val melee = MeleeAttackMessage(listOf(UUID(1, 2), UUID(3, 4)))
    val meleeBuf = FriendlyByteBuf(Unpooled.buffer())
    encodeTo(meleeBuf, melee)
    check(decodeFrom<MeleeAttackMessage>(meleeBuf).uuidList == melee.uuidList)

    // The heap of this check is 256 MB: an honoured 500M-element count dies with OutOfMemoryError.
    for (forged in listOf(500_000_000, Int.MAX_VALUE, -1)) {
        val buf = FriendlyByteBuf(Unpooled.buffer())
        buf.writeVarInt(forged)
        val outcome = runCatching { decodeFrom<DogTagFinishEditMessage>(buf) }.exceptionOrNull()
        check(outcome is SerializationException) { "forged outer count $forged: $outcome" }

        val list = FriendlyByteBuf(Unpooled.buffer())
        list.writeVarInt(forged)
        val listOutcome = runCatching { decodeFrom<MeleeAttackMessage>(list) }.exceptionOrNull()
        check(listOutcome is SerializationException) { "forged UUID count $forged: $listOutcome" }
    }

    // A forged inner length behind an honest outer count is rejected too.
    val inner = FriendlyByteBuf(Unpooled.buffer())
    inner.writeVarInt(1)
    inner.writeVarInt(500_000_000)
    val innerOutcome = runCatching { decodeFrom<DogTagFinishEditMessage>(inner) }.exceptionOrNull()
    check(innerOutcome is SerializationException) { "forged inner count: $innerOutcome" }
}
