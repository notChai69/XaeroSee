package dev.xaeroplayerfilter.mixin;

import dev.xaeroplayerfilter.PlayerFilters;
import dev.xaeroplayerfilter.PlayerFilters.Surface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElement;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementRenderProvider;

import java.util.Iterator;

@Mixin(value = PlayerTrackerMinimapElementRenderProvider.class, remap = false)
abstract class MinimapTrackerMixin {
    @Shadow private Iterator<PlayerTrackerMinimapElement<?>> iterator;

    @Inject(method = "begin", at = @At("RETURN"))
    private void filterPlayers(MinimapElementRenderLocation location, Object context, CallbackInfo callback) {
        Surface surface = location == MinimapElementRenderLocation.IN_WORLD ? Surface.WORLD : Surface.MAP;
        iterator = PlayerFilters.filter(iterator, surface, PlayerTrackerMinimapElement::getPlayerId);
    }
}
