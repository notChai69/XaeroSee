package dev.xaeroplayerfilter.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
interface GameRendererAccessor {
    @Accessor("fogRenderer")
    FogRenderer xaerosee$fogRenderer();
}
