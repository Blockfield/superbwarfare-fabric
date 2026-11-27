package com.atsuishio.superbwarfare.network.message.send

import com.atsuishio.superbwarfare.item.gun.GunItem
import com.atsuishio.superbwarfare.network.PayloadContext
import com.atsuishio.superbwarfare.network.ServerPacketPayload
import kotlinx.serialization.Serializable
import net.minecraft.world.entity.ai.gossip.GossipType
import net.minecraft.world.entity.npc.AbstractVillager
import net.minecraft.world.entity.npc.Villager
import net.minecraft.world.entity.schedule.Activity
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class AimVillagerMessage(
    val villagerId: Int,
) : ServerPacketPayload() {
    override fun PayloadContext.handler() {
        val sender = sender()
        if (sender.isSpectator || !sender.isAlive) return
        val entity = sender.level().getEntity(villagerId) as? AbstractVillager ?: return
        val holdingGun = sender.mainHandItem.item is GunItem
        val nowTick = sender.server.tickCount.toLong()
        if (!allowAim(sender.uuid, nowTick, sender.isSpectator, sender.isAlive, holdingGun, sender.distanceToSqr(entity)) { sender.hasLineOfSight(entity) }) {
            return
        }

        if (entity is Villager) {
            entity.gossips.add(sender.getUUID(), GossipType.MINOR_NEGATIVE, 10)
        }
        entity.getBrain().setActiveActivityIfPossible(Activity.PANIC)
    }

    companion object {
        // Matches ClientEventHandler.aimAtVillager (16-block SeekTool radius, 80-tick countdown).
        const val MAX_DISTANCE: Double = 16.0
        const val MAX_DISTANCE_SQR: Double = MAX_DISTANCE * MAX_DISTANCE
        const val COOLDOWN_TICKS: Long = 80L
        const val MAX_TRACKED_PLAYERS: Int = 512

        private val lastAimTick = ConcurrentHashMap<UUID, Long>()

        @JvmStatic
        fun allowAim(
            playerId: UUID,
            nowTick: Long,
            isSpectator: Boolean,
            isAlive: Boolean,
            holdingGun: Boolean,
            distanceSqr: Double,
            hasLineOfSight: () -> Boolean,
        ): Boolean {
            if (isSpectator || !isAlive) return false
            if (!holdingGun) return false
            if (!distanceSqr.isFinite() || distanceSqr < 0.0 || distanceSqr > MAX_DISTANCE_SQR) return false
            val previous = lastAimTick[playerId]
            if (previous != null && nowTick >= previous && nowTick - previous < COOLDOWN_TICKS) {
                return false
            }
            if (!hasLineOfSight()) return false
            if (lastAimTick.size >= MAX_TRACKED_PLAYERS && !lastAimTick.containsKey(playerId)) {
                lastAimTick.entries.removeIf { (_, tick) -> nowTick - tick >= COOLDOWN_TICKS || nowTick < tick }
                if (lastAimTick.size >= MAX_TRACKED_PLAYERS) {
                    return false
                }
            }
            lastAimTick[playerId] = nowTick
            return true
        }

        @JvmStatic
        fun resetCooldownsForTest() {
            lastAimTick.clear()
        }
    }
}
