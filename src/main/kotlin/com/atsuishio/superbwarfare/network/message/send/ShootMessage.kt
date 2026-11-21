package com.atsuishio.superbwarfare.network.message.send

import com.atsuishio.superbwarfare.data.gun.GunData.Companion.from
import com.atsuishio.superbwarfare.item.gun.GunItem
import com.atsuishio.superbwarfare.network.PayloadContext
import com.atsuishio.superbwarfare.network.ServerPacketPayload
import com.atsuishio.superbwarfare.serialization.kserializer.SerializedUUID
import com.atsuishio.superbwarfare.serialization.kserializer.SerializedVector3f
import com.atsuishio.superbwarfare.tools.toVec3
import kotlinx.serialization.Serializable

@Serializable
data class ShootMessage(
    val spread: Double,
    val zoom: Boolean,
    val uuid: SerializedUUID?,
    val targetPos: SerializedVector3f?,
) : ServerPacketPayload() {
    override fun PayloadContext.handler() {
        val player = sender()
        val stack = player.mainHandItem
        if (stack.item !is GunItem) return
        if (!validInput(spread, targetPos)) return

        if (targetPos == null) {
            from(stack).shoot(player, spread, zoom, uuid)
        } else {
            from(stack).shoot(player, spread, zoom, uuid, targetPos.toVec3())
        }
    }

    companion object {
        /**
         * The client supplies spread and the target. The projectile path narrows spread to Float
         * (1e300 becomes Infinity) and a negative spread is no player input, so both are refused
         * along with a non-finite target.
         */
        @JvmStatic
        fun validInput(
            spread: Double,
            targetPos: SerializedVector3f?,
        ): Boolean =
            spread >= 0.0 && spread.toFloat().isFinite() &&
                (targetPos == null || targetPos.x.isFinite() && targetPos.y.isFinite() && targetPos.z.isFinite())
    }
}
