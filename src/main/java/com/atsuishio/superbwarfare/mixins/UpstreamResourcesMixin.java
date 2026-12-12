package com.atsuishio.superbwarfare.mixins;

import com.atsuishio.superbwarfare.resources.UpstreamPack;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ReloadableResourceManager;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Mixin(ReloadableResourceManager.class)
public abstract class UpstreamResourcesMixin {
    @Shadow @Final private PackType type;

    @ModifyArg(
            method = "createReload",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/packs/resources/MultiPackResourceManager;<init>(Lnet/minecraft/server/packs/PackType;Ljava/util/List;)V"),
            index = 1)
    private List<PackResources> sbw$mountAssets(List<PackResources> packs) {
        if (type != PackType.CLIENT_RESOURCES) return packs;
        try {
            return UpstreamPack.mount(
                    packs, FabricLoader.getInstance().getGameDir().resolve(".cache/superbwarfare"));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load official Superb Warfare assets", e);
        }
    }
}
