package com.atsuishio.superbwarfare

import com.atsuishio.superbwarfare.network.decodeFrom
import com.atsuishio.superbwarfare.network.encodeTo
import com.atsuishio.superbwarfare.network.message.receive.PlayerVariablesSyncMessage
import com.atsuishio.superbwarfare.network.message.send.AdjustMortarAngleMessage
import com.atsuishio.superbwarfare.network.message.send.AdjustZoomFovMessage
import com.atsuishio.superbwarfare.network.message.send.AimVillagerMessage
import com.atsuishio.superbwarfare.network.message.send.DogTagFinishEditMessage
import com.atsuishio.superbwarfare.network.message.send.MeleeAttackMessage
import com.atsuishio.superbwarfare.network.message.send.ShootMessage
import io.netty.buffer.Unpooled
import kotlinx.serialization.SerializationException
import net.minecraft.network.FriendlyByteBuf
import org.joml.Vector3f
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

    // Maps share the decoder path: an honest round trip, a forged count and the smallest forged count.
    val vars = PlayerVariablesSyncMessage(7, mapOf(1.toByte() to 5, 2.toByte() to 6))
    val varsBuf = FriendlyByteBuf(Unpooled.buffer())
    encodeTo(varsBuf, vars)
    check(decodeFrom<PlayerVariablesSyncMessage>(varsBuf) == vars)
    val forgedMap = FriendlyByteBuf(Unpooled.buffer())
    forgedMap.writeVarInt(7)
    forgedMap.writeVarInt(500_000_000)
    check(runCatching { decodeFrom<PlayerVariablesSyncMessage>(forgedMap) }.exceptionOrNull() is SerializationException)

    // Boundary: a count of readableBytes() + 1 is the first one refused; readableBytes() itself is
    // within the bound (it then fails on the missing UUID bytes, but not as an oversized count).
    val over = FriendlyByteBuf(Unpooled.buffer())
    over.writeVarInt(4)
    over.writeBytes(ByteArray(3))
    val overOutcome = runCatching { decodeFrom<MeleeAttackMessage>(over) }.exceptionOrNull()
    check(overOutcome is SerializationException && "readable bytes" in overOutcome.message.orEmpty()) { "count 4 over 3 bytes: $overOutcome" }
    val atBound = FriendlyByteBuf(Unpooled.buffer())
    atBound.writeVarInt(3)
    atBound.writeBytes(ByteArray(3))
    val atBoundOutcome = runCatching { decodeFrom<MeleeAttackMessage>(atBound) }.exceptionOrNull()
    check(atBoundOutcome != null && "readable bytes" !in atBoundOutcome.message.orEmpty()) { "count 3 over 3 bytes: $atBoundOutcome" }
}

/** ShootMessage inputs the projectile path would narrow or multiply: only sane finite ones pass. */
fun shootMessageChecks() {
    val target = Vector3f(1f, 2f, 3f)
    check(ShootMessage.validInput(0.0, null))
    check(ShootMessage.validInput(1.5, target))
    check(ShootMessage.validInput(Float.MAX_VALUE.toDouble(), null)) // largest spread that stays a finite Float
    for (spread in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e300, Float.MAX_VALUE.toDouble() * 2, -0.1, -Double.MIN_VALUE)) {
        check(!ShootMessage.validInput(spread, null)) { "spread $spread accepted" }
    }
    for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
        check(!ShootMessage.validInput(1.0, Vector3f(bad, 0f, 0f))) { "target x $bad accepted" }
        check(!ShootMessage.validInput(1.0, Vector3f(0f, bad, 0f))) { "target y $bad accepted" }
        check(!ShootMessage.validInput(1.0, Vector3f(0f, 0f, bad))) { "target z $bad accepted" }
    }
    check(ShootMessage.validInput(-0.0, null)) // negative zero is zero spread
}

/** Finite scroll checks for mortar pitch and gun zoom/RPM, plus range/gun/LOS/cooldown bounds for aiming villagers. */
fun packetHardeningChecks() {
    // Mortar pitch rejects non-finite scroll and current pitch instead of writing NaN into entity data.
    for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
        check(!AdjustMortarAngleMessage.validScroll(bad)) { "mortar scroll $bad accepted" }
        check(AdjustMortarAngleMessage.computeTargetPitch(-45f, bad) == null) { "mortar pitch accepted $bad" }
    }
    check(AdjustMortarAngleMessage.computeTargetPitch(Float.NaN, 1.0) == null)
    check(AdjustMortarAngleMessage.computeTargetPitch(-45f, 2.0) == -44f)
    check(AdjustMortarAngleMessage.computeTargetPitch(-88f, -10.0) == -89f)
    check(AdjustMortarAngleMessage.computeTargetPitch(-21f, 10.0) == -20f)
    // Spectators and dead players cannot touch the mortar.
    check(AdjustMortarAngleMessage.allowAdjust(isSpectator = false, isAlive = true))
    check(!AdjustMortarAngleMessage.allowAdjust(isSpectator = true, isAlive = true))
    check(!AdjustMortarAngleMessage.allowAdjust(isSpectator = false, isAlive = false))

    // Zoom/FOV and Minigun RPM reject non-finite scroll instead of poisoning item NBT.
    for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
        check(!AdjustZoomFovMessage.validScroll(bad)) { "zoom scroll $bad accepted" }
        check(AdjustZoomFovMessage.computeCustomZoom(1.0, bad, 0.0, 4.0) == null) { "zoom accepted $bad" }
        check(AdjustZoomFovMessage.computeMinigunCustomRpm(0, bad) == null) { "minigun rpm accepted $bad" }
    }
    check(AdjustZoomFovMessage.computeCustomZoom(1.0, 2.0, 0.0, 4.0) == 2.0)
    check(AdjustZoomFovMessage.computeCustomZoom(Double.NaN, 2.0, 0.0, 4.0) == 1.0)
    check(AdjustZoomFovMessage.computeMinigunCustomRpm(0, 1.0) == 50)
    // Guns without adjustable zoom keep no CustomZoom: the server rejects the write.
    check(AdjustZoomFovMessage.computeCustomZoom(1.0, 2.0, 0.0, 4.0, canAdjustZoom = true) == 2.0)
    check(AdjustZoomFovMessage.computeCustomZoom(1.0, 2.0, 0.0, 4.0, canAdjustZoom = false) == null)

    // AimVillagerMessage requires gun in hand, <= 16-block distance, line of sight, and 80-tick cooldown.
    AimVillagerMessage.resetCooldownsForTest()
    val player = UUID(1, 2)
    // Spectators and dead players cannot panic villagers.
    check(!AimVillagerMessage.allowAim(UUID(1, 9), 100L, isSpectator = true, isAlive = true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(UUID(1, 10), 100L, isSpectator = false, isAlive = false, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    // The block raycast runs only after the cheap gun/distance/cooldown checks pass.
    var losCalls = 0
    val armedLos: () -> Boolean = {
        losCalls++
        true
    }
    check(!AimVillagerMessage.allowAim(UUID(1, 11), 100L, false, true, holdingGun = false, distanceSqr = 4.0, hasLineOfSight = armedLos))
    check(!AimVillagerMessage.allowAim(UUID(1, 12), 100L, false, true, holdingGun = true, distanceSqr = 17.0 * 17.0, hasLineOfSight = armedLos))
    check(losCalls == 0) { "line of sight ran before cheap checks" }
    check(AimVillagerMessage.allowAim(UUID(1, 13), 100L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = armedLos))
    check(losCalls == 1)
    check(!AimVillagerMessage.allowAim(UUID(1, 13), 101L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = armedLos))
    check(losCalls == 1) { "line of sight ran while on cooldown" }
    check(!AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = false, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { false }))
    check(!AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = true, distanceSqr = 17.0 * 17.0, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = true, distanceSqr = Double.NaN, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = true, distanceSqr = -1.0, hasLineOfSight = { true }))
    // Rejected calls must not arm the cooldown: the first valid call at tick 100 passes.
    check(AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = true, distanceSqr = 16.0 * 16.0, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(player, 100L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(player, 179L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(AimVillagerMessage.allowAim(player, 180L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))

    // Filling the tracker with active cooldowns rejects untracked players instead of clearing active entries.
    AimVillagerMessage.resetCooldownsForTest()
    val firstTracked = UUID(2, 0)
    for (i in 0 until AimVillagerMessage.MAX_TRACKED_PLAYERS) {
        check(AimVillagerMessage.allowAim(UUID(2, i.toLong()), 200L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    }
    val overflowPlayer = UUID(3, 1)
    check(!AimVillagerMessage.allowAim(overflowPlayer, 200L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(!AimVillagerMessage.allowAim(firstTracked, 200L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(AimVillagerMessage.allowAim(firstTracked, 280L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    check(AimVillagerMessage.allowAim(overflowPlayer, 280L, false, true, holdingGun = true, distanceSqr = 4.0, hasLineOfSight = { true }))
    AimVillagerMessage.resetCooldownsForTest()
}
