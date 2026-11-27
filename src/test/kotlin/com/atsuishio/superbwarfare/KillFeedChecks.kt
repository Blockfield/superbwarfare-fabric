package com.atsuishio.superbwarfare

import com.atsuishio.superbwarfare.compat.tacz.TaczHeadshotCompat
import com.atsuishio.superbwarfare.data.dataLoaderSerializeCacheChecks
import com.atsuishio.superbwarfare.entity.projectile.smokeChecks
import com.atsuishio.superbwarfare.tools.DamageTypeTool
import com.atsuishio.superbwarfare.tools.KillFeedLayout
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.damagesource.DamageTypes

fun main() {
    deferredRegisterChecks()
    TaczHeadshotCompat.recordHit(10, true)
    check(TaczHeadshotCompat.isHeadshot(10))
    check(!TaczHeadshotCompat.isHeadshot(11))
    check(!TaczHeadshotCompat.isHeadshot(null as Int?))
    TaczHeadshotCompat.recordHit(10, false)
    check(!TaczHeadshotCompat.isHeadshot(10))
    TaczHeadshotCompat.recordHit(11, true)
    check(!TaczHeadshotCompat.isHeadshot(10))
    check(TaczHeadshotCompat.isHeadshot(11))
    check(DamageTypeTool.isKnifeDamage(DamageTypes.PLAYER_ATTACK))
    check(DamageTypeTool.isKnifeDamage(ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.parse("blockfield:knife"))))
    check(!DamageTypeTool.isKnifeDamage(DamageTypes.ARROW))
    check(!DamageTypeTool.isKnifeDamage(ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.parse("tacz:bullet"))))
    check(KillFeedLayout.isCompatGunStack("item.tacz.modern_kinetic_gun", false))
    check(KillFeedLayout.isCompatGunStack("item.tacz.modern_kinetic_gun", true))
    check(KillFeedLayout.isCompatGunStack("item.superbwarfare.sentinel", true))
    check(!KillFeedLayout.isCompatGunStack("item.minecraft.iron_sword", false))
    check(!KillFeedLayout.isCompatGunStack("tacz:modern_kinetic_gun", false))
    check(KillFeedLayout.weaponAdvancePx(true) == 36f)
    check(KillFeedLayout.weaponAdvancePx(false) == 0f)
    check(KillFeedLayout.damageAdvancePx(true) == 18f)
    check(KillFeedLayout.damageAdvancePx(false) == 0f)
    check(KillFeedLayout.headshotAdvancePx(true) == 18f)
    check(KillFeedLayout.headshotAdvancePx(false) == 0f)
    check(KillFeedLayout.compatWeaponAdvancePx(true) == 18f)
    check(KillFeedLayout.compatWeaponAdvancePx(false) == 0f)
    // Per-bullet map: foreign hits must not wipe each other; overflow drops oldest.
    TaczHeadshotCompat.recordHit(100, true)
    TaczHeadshotCompat.recordHit(101, false)
    check(TaczHeadshotCompat.isHeadshot(100))
    check(!TaczHeadshotCompat.isHeadshot(101))
    for (id in 200..460) TaczHeadshotCompat.recordHit(id, true)
    check(!TaczHeadshotCompat.isHeadshot(100))
    check(TaczHeadshotCompat.isHeadshot(460))
    meleeReachChecks()
    smokeChecks()
    iffNbtChecks()
    byteBufSerializerChecks()
    shootMessageChecks()
    packetHardeningChecks()
    dataLoaderSerializeCacheChecks()
    println("Kill feed, melee reach, smoke and deferred registration checks passed")
}
