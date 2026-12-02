package dev.xaeroplayerfilter.mixin;

import dev.xaeroplayerfilter.PlayerFilters;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.radar.render.element.RadarElementReader;
import xaero.hud.minimap.radar.render.element.RadarRenderContext;

@Mixin(value = RadarElementReader.class, remap = false)
abstract class EntityRadarMixin {
    @Inject(
        method = "isHidden(Lnet/minecraft/world/entity/Entity;Lxaero/hud/minimap/radar/render/element/RadarRenderContext;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void hideFilteredPlayers(Entity entity, RadarRenderContext context, CallbackInfoReturnable<Boolean> callback) {
        if (entity instanceof Player player && !PlayerFilters.allowsMapName(player.getGameProfile().name())) {
            callback.setReturnValue(true);
        }
    }
}
