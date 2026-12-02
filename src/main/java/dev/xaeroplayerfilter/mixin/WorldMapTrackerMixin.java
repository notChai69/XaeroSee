package dev.xaeroplayerfilter.mixin;

import dev.xaeroplayerfilter.PlayerFilters;
import dev.xaeroplayerfilter.PlayerFilters.Surface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.map.element.render.ElementRenderLocation;
import xaero.map.radar.tracker.PlayerTrackerMapElement;
import xaero.map.radar.tracker.PlayerTrackerMapElementRenderProvider;

import java.util.Iterator;

@Mixin(value = PlayerTrackerMapElementRenderProvider.class, remap = false)
abstract class WorldMapTrackerMixin {
    @Shadow private Iterator<PlayerTrackerMapElement<?>> iterator;

    @Inject(method = "begin", at = @At("RETURN"))
    private void filterPlayers(ElementRenderLocation location, Object context, CallbackInfo callback) {
        iterator = PlayerFilters.filter(iterator, Surface.MAP, PlayerTrackerMapElement::getPlayerId);
    }
}
