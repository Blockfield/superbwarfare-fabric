package com.atsuishio.superbwarfare.data

import com.atsuishio.superbwarfare.data.gun.DefaultGunData
import com.atsuishio.superbwarfare.data.gun.ProjectileInfo
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData
import com.atsuishio.superbwarfare.data.vehicle_skin.SkinInfo
import com.atsuishio.superbwarfare.data.vehicle_skin.VehicleSkinData
import com.atsuishio.superbwarfare.network.decodeFrom
import com.atsuishio.superbwarfare.network.encodeTo
import com.atsuishio.superbwarfare.network.message.receive.DataSyncMessage
import io.netty.buffer.Unpooled
import net.minecraft.SharedConstants
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.Bootstrap
import net.minecraft.server.packs.PackResources
import net.minecraft.server.packs.resources.IoSupplier
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.server.packs.resources.Resource
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.util.profiling.InactiveProfiler
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.lang.reflect.Proxy
import java.nio.charset.StandardCharsets
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.function.Predicate

private fun runReload(
    listener: ComplexJsonResourceReloadListener,
    resourceManager: ResourceManager,
    betweenPrepareAndApply: () -> Unit = {},
) {
    val barrier =
        object : PreparableReloadListener.PreparationBarrier {
            override fun <T> wait(backgroundResult: T): CompletableFuture<T> {
                betweenPrepareAndApply()
                return CompletableFuture.completedFuture(backgroundResult)
            }
        }
    val direct = Executor { it.run() }
    listener
        .reload(
            barrier,
            resourceManager,
            InactiveProfiler.INSTANCE,
            InactiveProfiler.INSTANCE,
            direct,
            direct,
        ).join()
}

private fun skinData(
    id: String,
    priority: Int,
): VehicleSkinData = VehicleSkinData(listOf(SkinInfo(id = id, name = id, priority = priority)))

private fun projectileInfo(id: String): ProjectileInfo =
    ProjectileInfo().apply {
        itemId = id
    }

private fun encodePacketBytes(msg: DataSyncMessage): ByteArray {
    val buf = FriendlyByteBuf(Unpooled.buffer())
    encodeTo(buf, msg)
    val bytes = ByteArray(buf.readableBytes())
    buf.readBytes(bytes)
    return bytes
}

private fun fakeResourceManager(files: Map<ResourceLocation, String>): ResourceManager {
    val pack =
        Proxy.newProxyInstance(
            PackResources::class.java.classLoader,
            arrayOf(PackResources::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "packId" -> "test"
                "toString" -> "TestPack"
                else -> null
            }
        } as PackResources

    return Proxy.newProxyInstance(
        ResourceManager::class.java.classLoader,
        arrayOf(ResourceManager::class.java),
    ) { _, method, args ->
        when (method.name) {
            "listResources" -> {
                val prefix = args[0] as String

                @Suppress("UNCHECKED_CAST")
                val filter = args[1] as Predicate<ResourceLocation>
                val out = linkedMapOf<ResourceLocation, Resource>()
                for ((loc, body) in files) {
                    if (loc.path.startsWith("$prefix/") && filter.test(loc)) {
                        val supplier =
                            IoSupplier<InputStream> {
                                ByteArrayInputStream(body.toByteArray(StandardCharsets.UTF_8))
                            }
                        out[loc] = Resource(pack, supplier)
                    }
                }
                out
            }

            "toString" -> {
                "TestResourceManager"
            }

            else -> {
                throw UnsupportedOperationException("Unexpected ResourceManager call: ${method.name}")
            }
        }
    } as ResourceManager
}

private fun assertWireBytesIdentical(
    path: String,
    data: DataLoader.GeneralData<*>,
) {
    val uncached = data.serializeUncached()
    val first = data.serializeToString()
    val second = data.serializeToString()
    check(first === second) { "expected cached String instance reuse for $path" }
    check(first == uncached) { "cached JSON differed from uncached for $path" }

    val uncachedBytes = encodePacketBytes(DataSyncMessage(path, uncached))
    val cachedBytes = encodePacketBytes(DataSyncMessage(path, second))
    check(cachedBytes.contentEquals(uncachedBytes)) { "encoded DataSyncMessage wire bytes differed for $path" }

    val decoded = decodeFrom<DataSyncMessage>(FriendlyByteBuf(Unpooled.wrappedBuffer(cachedBytes)))
    check(decoded.path == path && decoded.jsonData == uncached) { "decoded DataSyncMessage mismatch for $path" }
}

private fun checkDataMapMutatorInvalidation() {
    val key = "sbw/test_cache_mutators"
    try {
        val proxy: DataMap<VehicleSkinData> =
            DataLoader.createData(key, VehicleSkinData::class.java, synced = true, isKtData = true)
        val general = DataLoader.LOADED_DATA[key]!!

        fun assertFreshAndCached(step: String) {
            val fresh = general.serializeUncached()
            val first = general.serializeToString()
            val second = general.serializeToString()
            check(first == fresh) { "$step: serialized JSON did not match fresh dataMap" }
            check(first === second) { "$step: second call did not reuse cached String" }
            assertWireBytesIdentical(key, general)
        }

        // put
        proxy["a"] = skinData("s1", 1)
        assertFreshAndCached("put")

        // putIfAbsent: existing key preserves cache, missing key invalidates
        val beforeExisting = general.serializeToString()
        proxy.putIfAbsent("a", skinData("ignored", 99))
        check(general.serializeToString() === beforeExisting) { "putIfAbsent on existing key should preserve cache" }
        proxy.putIfAbsent("b", skinData("s2", 2))
        check(general.serializeToString() !== beforeExisting) { "putIfAbsent on new key must invalidate cache" }
        assertFreshAndCached("putIfAbsent")

        // putAll
        proxy.putAll(mapOf("c" to skinData("s3", 3), "d" to skinData("s4", 4)))
        assertFreshAndCached("putAll")

        // replace(key, value)
        proxy.replace("b", skinData("s2_replaced", 20))
        assertFreshAndCached("replace(k,v)")

        // replace(key, oldValue, newValue)
        val beforeMissedReplace = general.serializeToString()
        check(!proxy.replace("b", skinData("wrong", 0), skinData("nope", 0)))
        check(general.serializeToString() === beforeMissedReplace) { "unmatched replace should preserve cache" }
        check(proxy.replace("b", skinData("s2_replaced", 20), skinData("s2_cas", 21)))
        assertFreshAndCached("replace(k,old,new)")

        // replaceAll
        proxy.replaceAll { _, v -> VehicleSkinData(v.skins.map { it.copy(priority = it.priority + 100) }) }
        assertFreshAndCached("replaceAll")

        // computeIfAbsent: present key preserves cache, missing key invalidates
        val beforeComputeHit = general.serializeToString()
        proxy.computeIfAbsent("a") { skinData("never", 0) }
        check(general.serializeToString() === beforeComputeHit) { "computeIfAbsent hit should preserve cache" }
        proxy.computeIfAbsent("e") { skinData("s5", 5) }
        assertFreshAndCached("computeIfAbsent")

        // computeIfPresent
        proxy.computeIfPresent("e") { _, _ -> skinData("s5_updated", 50) }
        assertFreshAndCached("computeIfPresent")

        // compute
        proxy.compute("f") { _, _ -> skinData("s6", 6) }
        assertFreshAndCached("compute")

        // merge
        proxy.merge("f", skinData("s6_merged", 60)) { _, newVal -> newVal }
        assertFreshAndCached("merge")

        // remove(key)
        proxy.remove("f")
        assertFreshAndCached("remove(k)")

        // remove(key, value)
        val beforeMissedRemove = general.serializeToString()
        check(!proxy.remove("e", skinData("wrong", 0)))
        check(general.serializeToString() === beforeMissedRemove) { "unmatched remove(k,v) should preserve cache" }
        check(proxy.remove("e", skinData("s5_updated", 50)))
        assertFreshAndCached("remove(k,v)")

        // keySet().remove / iterator().remove / clear
        check(proxy.keys.remove("d"))
        assertFreshAndCached("keySet.remove")

        val it = proxy.keys.iterator()
        check(it.hasNext())
        it.next()
        it.remove()
        assertFreshAndCached("keySet.iterator.remove")

        proxy.keys.clear()
        check(general.serializeToString() == "{}") { "keySet.clear must produce empty JSON" }
        assertFreshAndCached("keySet.clear")

        // clear
        proxy["z"] = skinData("last", 7)
        assertFreshAndCached("repopulate")
        proxy.clear()
        check(general.serializeToString() == "{}") { "clear must produce empty JSON" }
        assertFreshAndCached("clear")
    } finally {
        DataLoader.LOADED_DATA.remove(key)
    }
}

private fun checkGsonDataCachingAndInvalidation() {
    val key = "sbw/test_cache_gson"
    try {
        val proxy: DataMap<ProjectileInfo> =
            DataLoader.createData(key, ProjectileInfo::class.java, synced = true, isKtData = false)
        val general = DataLoader.LOADED_DATA[key]!!

        proxy["superbwarfare:arrow"] = projectileInfo("superbwarfare:arrow")
        assertWireBytesIdentical(key, general)

        proxy["superbwarfare:trident"] = projectileInfo("superbwarfare:trident")
        assertWireBytesIdentical(key, general)

        proxy.clear()
        check(general.serializeToString() == "{}")
        assertWireBytesIdentical(key, general)
    } finally {
        DataLoader.LOADED_DATA.remove(key)
    }
}

private fun checkReloadListenerAndDatapackSyncPaths() {
    SharedConstants.tryDetectVersion()
    Bootstrap.bootStrap()
    val ktKey = "sbw/test_reload_skins"
    val gsonKey = "sbw/test_reload_proj"
    val vehicleKey = "sbw/test_reload_vehicles"
    val gunKey = "sbw/test_reload_guns"
    val registry = mutableMapOf<String, DataLoader.GeneralData<*>>()

    fun <T> registerIn(
        dir: String,
        clazz: Class<T>,
        isKt: Boolean,
    ): DataLoader.GeneralData<T> {
        val proxy = DataMap<T>(dir, registry)
        val data = DataLoader.GeneralData(clazz, proxy, HashMap(), synced = true, isKtData = isKt, onReload = null)
        registry[dir] = data
        return data
    }

    val skinsData = registerIn(ktKey, VehicleSkinData::class.java, isKt = true)
    val projData = registerIn(gsonKey, ProjectileInfo::class.java, isKt = false)
    val vehicleData = registerIn(vehicleKey, DefaultVehicleData::class.java, isKt = true)
    val gunData = registerIn(gunKey, DefaultGunData::class.java, isKt = true)

    val loader = DataLoader::class.java.classLoader
    val ah6Json =
        loader
            .getResourceAsStream("data/superbwarfare/sbw/vehicles/ah_6.json")!!
            .bufferedReader(StandardCharsets.UTF_8)
            .use { it.readText() }
    val gunJson = """{"Damage":12.5,"RPM":600,"Magazine":30,"ReloadTime":40}"""

    val listener = ComplexJsonResourceReloadListener(registry)
    val rm1 =
        fakeResourceManager(
            mapOf(
                ResourceLocation.fromNamespaceAndPath("superbwarfare", "$ktKey/truck.json") to
                    """{"Skins":[{"Id":"v1","Name":"V1","Texture":"t1","Priority":1}]}""",
                ResourceLocation.fromNamespaceAndPath("superbwarfare", "$gsonKey/arrow.json") to
                    """{"Type":"superbwarfare:arrow"}""",
                ResourceLocation.fromNamespaceAndPath("superbwarfare", "$vehicleKey/ah_6.json") to ah6Json,
                ResourceLocation.fromNamespaceAndPath("superbwarfare", "$gunKey/ak_47.json") to gunJson,
            ),
        )

    // Populate stale caches before reload
    skinsData.dataMap["stale"] = skinData("stale", 0)
    val staleSkins = skinsData.serializeToString()
    projData.dataMap["stale"] = projectileInfo("stale")
    val staleProj = projData.serializeToString()

    // ComplexJsonResourceReloadListener#prepare must invalidate and load new data,
    // and #apply must also invalidate (covers direct mutation / race before apply).
    var cachedBeforeApply: String? = null
    runReload(listener, rm1) {
        val afterPrepareSkins = skinsData.serializeToString()
        check(afterPrepareSkins != staleSkins && "\"v1\"" in afterPrepareSkins) { "prepare did not invalidate kt cache" }
        check(projData.serializeToString() != staleProj) { "prepare did not invalidate gson cache" }
        assertWireBytesIdentical(ktKey, skinsData)
        assertWireBytesIdentical(gsonKey, projData)
        assertWireBytesIdentical(vehicleKey, vehicleData)
        assertWireBytesIdentical(gunKey, gunData)

        cachedBeforeApply = skinsData.serializeToString()
        skinsData.dataMap["direct_pre_apply"] = skinData("direct", 9)
        check(skinsData.serializeToString() === cachedBeforeApply) { "direct dataMap write before apply should still hit cache" }
    }
    val afterApply = skinsData.serializeToString()
    check(afterApply !== cachedBeforeApply && "\"direct\"" in afterApply) { "apply must invalidate cache" }
    assertWireBytesIdentical(ktKey, skinsData)

    // Second reload with changed content must invalidate again
    val rm2 =
        fakeResourceManager(
            mapOf(
                ResourceLocation.fromNamespaceAndPath("superbwarfare", "$ktKey/truck.json") to
                    """{"Skins":[{"Id":"v2","Name":"V2","Texture":"t2","Priority":2}]}""",
            ),
        )
    runReload(listener, rm2)
    val reloadedSkins = skinsData.serializeToString()
    check("\"v2\"" in reloadedSkins && "\"v1\"" !in reloadedSkins) { "second reload returned stale skins" }
    check(projData.serializeToString() == "{}") { "empty reload did not invalidate gson cache" }
    assertWireBytesIdentical(ktKey, skinsData)

    // /reload (onDataPackSync with player == null -> collectSyncMessages(reload = true)) vs login (reload = false)
    val syncKey = "sbw/test_reload_sync"
    try {
        val syncProxy: DataMap<VehicleSkinData> =
            DataLoader.createData(syncKey, VehicleSkinData::class.java, synced = true, isKtData = true)
        val syncData = DataLoader.LOADED_DATA[syncKey]!!
        syncProxy["unit"] = skinData("initial", 1)

        val login1 = DataLoader.collectSyncMessages(reload = false).single { it.path == syncKey }
        val login2 = DataLoader.collectSyncMessages(reload = false).single { it.path == syncKey }
        check(login1.jsonData === login2.jsonData) { "player login sync must reuse cached String" }

        // Direct external write simulating another reload listener mutating dataMap during /reload
        syncData.dataMap["unit"] = skinData("reloaded_external", 2)
        val afterReload = DataLoader.collectSyncMessages(reload = true).single { it.path == syncKey }
        check("\"reloaded_external\"" in afterReload.jsonData) { "/reload sync must invalidate cache" }
        val loginAfterReload = DataLoader.collectSyncMessages(reload = false).single { it.path == syncKey }
        check(loginAfterReload.jsonData === afterReload.jsonData) { "login after /reload must reuse refreshed cache" }

        // Client receiving DataSyncMessage invalidates its cache too
        val wireBytes = encodePacketBytes(DataSyncMessage(syncKey, """{"unit":{"Skins":[{"Id":"from_server","Name":"S","Texture":"","Priority":3}]}}"""))
        decodeFrom<DataSyncMessage>(FriendlyByteBuf(Unpooled.wrappedBuffer(wireBytes))).applyToLoadedData()
        val afterClientSync = syncData.serializeToString()
        check("\"from_server\"" in afterClientSync && afterClientSync !== loginAfterReload.jsonData) {
            "DataSyncMessage apply must invalidate cache"
        }
    } finally {
        DataLoader.LOADED_DATA.remove(syncKey)
    }
}

fun dataLoaderSerializeCacheChecks() {
    checkDataMapMutatorInvalidation()
    checkGsonDataCachingAndInvalidation()
    checkReloadListenerAndDatapackSyncPaths()
}
