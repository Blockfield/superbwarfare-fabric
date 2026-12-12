package com.atsuishio.superbwarfare.resources;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipFile;

/** Exposes only client assets. Never put the NeoForge archive on Fabric's class path. */
public final class UpstreamPack extends AbstractPackResources {
    private final ZipFile zip;
    private final Map<ResourceLocation, IoSupplier<InputStream>> entries = new HashMap<>();
    private final Set<String> namespaces;

    public static List<PackResources> mount(List<PackResources> packs, Path cache)
            throws IOException {
        Path jar = OfficialAssets.resolve(cache);
        var result = new ArrayList<>(packs);
        // Local additions, translations and player-selected packs must retain priority.
        var base = new UpstreamPack(jar, false);
        result.addFirst(base);
        try {
            for (int i = 1; i < result.size(); i++) {
                if ("superbwarfare:sbw_legacy".equals(result.get(i).packId())) {
                    result.add(i, new UpstreamPack(jar, true));
                    break;
                }
            }
            return result;
        } catch (IOException | RuntimeException e) {
            base.close();
            throw e;
        }
    }

    private UpstreamPack(Path jar, boolean legacy) throws IOException {
        super(
                new PackLocationInfo(
                        legacy ? "sbw_legacy_assets" : "sbw_assets",
                        Component.literal("Superb Warfare"),
                        PackSource.BUILT_IN,
                        Optional.empty()));
        namespaces = legacy ? Set.of("superbwarfare") : Set.of("superbwarfare", "minecraft");
        String prefix = legacy ? "resourcepacks/sbw_legacy/assets/" : "assets/";
        zip = new ZipFile(jar.toFile());
        try {
            var files = zip.entries();
            while (files.hasMoreElements()) {
                var file = files.nextElement();
                String name = file.getName();
                if (file.isDirectory() || !name.startsWith(prefix)) continue;
                String path =
                        name.substring(prefix.length())
                                .replaceFirst("/", ":")
                                .replace(
                                        "superbwarfare:textures/slot/",
                                        "superbwarfare:textures/gui/slot/")
                                .replace("Minigun_fire.wav", "minigun_fire.wav");
                ResourceLocation id = ResourceLocation.tryParse(path);
                if (id != null && namespaces.contains(id.getNamespace())) {
                    entries.put(id, () -> zip.getInputStream(file));
                }
            }
            if (!legacy) adapt();
        } catch (IOException | RuntimeException e) {
            zip.close();
            throw e;
        }
    }

    private JsonObject json(ResourceLocation id) throws IOException {
        try (var in = new InputStreamReader(entries.get(id).get(), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    private void replace(ResourceLocation id, JsonObject data) {
        byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
        entries.put(id, () -> new ByteArrayInputStream(bytes));
    }

    private void adapt() throws IOException {
        for (var id : entries.keySet()) {
            if (!id.getPath().startsWith("lang/") || !id.getPath().endsWith(".json")) continue;
            var translations = json(id);
            for (String slot : List.of("dog_tag", "iff", "tactical_terminal")) {
                var value = translations.remove("curios.identifier." + slot);
                if (value != null) translations.add("accessories.slot." + slot, value);
            }
            replace(id, translations);
        }
        var sounds = ResourceLocation.parse("superbwarfare:sounds.json");
        var audio = json(sounds);
        audio.getAsJsonObject("drone_engine")
                .getAsJsonArray("sounds")
                .get(0)
                .getAsJsonObject()
                .addProperty("attenuation_distance", 128);
        replace(sounds, audio);

        // Fabric does not inherit a custom OBJ loader through a vanilla item parent.
        var item = ResourceLocation.parse("superbwarfare:models/item/dragon_teeth.json");
        var itemModel = json(item);
        var block = json(ResourceLocation.parse("superbwarfare:models/block/dragon_teeth.json"));
        var part = block.getAsJsonObject("children").getAsJsonObject("part1");
        itemModel.remove("parent");
        for (String key : List.of("loader", "model", "textures")) itemModel.add(key, part.get(key));
        itemModel
                .getAsJsonObject("textures")
                .add("particle", block.getAsJsonObject("textures").get("particle"));
        replace(item, itemModel);
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        return type == PackType.CLIENT_RESOURCES ? entries.get(id) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput out) {
        if (type != PackType.CLIENT_RESOURCES) return;
        String prefix = path.isEmpty() ? "" : path + "/";
        entries.forEach(
                (id, open) -> {
                    if (namespace.equals(id.getNamespace()) && id.getPath().startsWith(prefix))
                        out.accept(id, open);
                });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? namespaces : Set.of();
    }

    @Override
    public void close() {
        try {
            zip.close();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
