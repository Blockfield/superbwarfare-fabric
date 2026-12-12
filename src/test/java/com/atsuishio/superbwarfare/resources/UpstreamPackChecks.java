package com.atsuishio.superbwarfare.resources;

import com.google.gson.JsonParser;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class UpstreamPackChecks {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws IOException {
        Path cache = Path.of(args.length == 0 ? "build/official-assets" : args[0]);
        var client = PackType.CLIENT_RESOURCES;
        var base = UpstreamPack.mount(List.of(), cache);
        try (var assets = new MultiPackResourceManager(client, base)) {
            check(base.size() == 1, "legacy assets must be opt-in");
            check(base.getFirst().getNamespaces(PackType.SERVER_DATA).isEmpty(), "no server data");
            check(
                    assets.getNamespaces().equals(java.util.Set.of("superbwarfare", "minecraft")),
                    "asset namespaces");
            var slots =
                    assets.listResources("textures/gui/slot", id -> id.getPath().endsWith(".png"));
            check(slots.size() == 3, "all three Accessories icons");
            var sounds = ResourceLocation.parse("superbwarfare:sounds.json");
            try (var reader = assets.getResourceOrThrow(sounds).openAsReader()) {
                var sound =
                        JsonParser.parseReader(reader)
                                .getAsJsonObject()
                                .getAsJsonObject("drone_engine");
                check(
                        sound.getAsJsonArray("sounds")
                                        .get(0)
                                        .getAsJsonObject()
                                        .get("attenuation_distance")
                                        .getAsInt()
                                == 128,
                        "Fabric sound override");
            }
        }
        var legacy =
                new PathPackResources(
                        new PackLocationInfo(
                                "superbwarfare:sbw_legacy",
                                Component.empty(),
                                PackSource.BUILT_IN,
                                Optional.empty()),
                        Path.of("src/main/resources/resourcepacks/sbw_legacy"));
        try (var assets =
                new MultiPackResourceManager(client, UpstreamPack.mount(List.of(legacy), cache))) {
            var icon = ResourceLocation.parse("superbwarfare:textures/item/copper_plate.png");
            check(
                    assets.getResourceOrThrow(icon).sourcePackId().equals("sbw_legacy_assets"),
                    "legacy texture priority");
        }
    }
}
