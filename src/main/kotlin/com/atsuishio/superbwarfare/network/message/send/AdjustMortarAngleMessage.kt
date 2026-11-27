package com.atsuishio.superbwarfare.network.message.send

import com.atsuishio.superbwarfare.entity.vehicle.MortarEntity
import com.atsuishio.superbwarfare.init.ModSounds
import com.atsuishio.superbwarfare.network.PayloadContext
import com.atsuishio.superbwarfare.network.ServerPacketPayload
import com.atsuishio.superbwarfare.tools.SoundTool
import com.atsuishio.superbwarfare.tools.TraceTool
import kotlinx.serialization.Serializable
import net.minecraft.util.Mth

@Serializable
data class AdjustMortarAngleMessage(
    val scroll: Double,
) : ServerPacketPayload() {
    override fun PayloadContext.handler() {
        if (!validScroll(scroll)) return
        val player = sender()
        if (!allowAdjust(player.isSpectator, player.isAlive)) return
        val looking = TraceTool.findLookingEntity(player, 6.0) as? MortarEntity ?: return
        val nextPitch = computeTargetPitch(looking.getEntityData().get(MortarEntity.TARGET_PITCH), scroll) ?: return

        looking.getEntityData().set(MortarEntity.TARGET_PITCH, nextPitch)

        SoundTool.playLocalSound(player, ModSounds.ADJUST_FOV.get(), 1f, 0.7f)
    }

    companion object {
        @JvmStatic
        fun validScroll(scroll: Double): Boolean = scroll.isFinite()

        @JvmStatic
        fun allowAdjust(
            isSpectator: Boolean,
            isAlive: Boolean,
        ): Boolean = !isSpectator && isAlive

        @JvmStatic
        fun computeTargetPitch(
            currentPitch: Float,
            scroll: Double,
        ): Float? {
            if (!scroll.isFinite() || !currentPitch.isFinite()) return null
            return Mth.clamp(currentPitch + 0.5 * scroll, -89.0, -20.0).toFloat()
        }
    }
}
