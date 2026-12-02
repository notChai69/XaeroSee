package dev.xaeroplayerfilter.mixin;

import dev.xaeroplayerfilter.TrackedPlayerModels;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.element.render.MinimapElementGraphics;
import xaero.hud.minimap.element.render.MinimapElementRenderInfo;
import xaero.hud.minimap.element.render.MinimapElementRenderLocation;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElement;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElementRenderer;

@Mixin(value = PlayerTrackerMinimapElementRenderer.class, remap = false)
abstract class WorldTrackerMarkerMixin {
    private static final String RENDER_MARKER = "renderElement(Lxaero/hud/minimap/player/tracker/PlayerTrackerMinimapElement;ZZDFDDLxaero/hud/minimap/element/render/MinimapElementRenderInfo;Lxaero/hud/minimap/element/render/MinimapElementGraphics;Lxaero/lib/client/graphics/XaeroBufferProvider;)Z";

    @Inject(method = RENDER_MARKER, at = @At("RETURN"))
    private void recordVisibleWorldMarker(PlayerTrackerMinimapElement<?> element, boolean hovered, boolean firstPass,
                                          double depth, float scale, double offsetX, double offsetY,
                                          MinimapElementRenderInfo info, MinimapElementGraphics graphics,
                                          @Coerce Object bufferProvider, CallbackInfoReturnable<Boolean> callback) {
        if (info.location == MinimapElementRenderLocation.IN_WORLD && callback.getReturnValueZ()) {
            TrackedPlayerModels.markWorldMarker(element);
        }
    }

    @Inject(method = RENDER_MARKER, at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void offsetWorldMarker(PlayerTrackerMinimapElement<?> element, boolean hovered, boolean firstPass,
                                   double depth, float scale, double offsetX, double offsetY,
                                   MinimapElementRenderInfo info, MinimapElementGraphics graphics,
                                   @Coerce Object bufferProvider, CallbackInfoReturnable<Boolean> callback) {
        if (info.location == MinimapElementRenderLocation.IN_WORLD
            && TrackedPlayerModels.hasVisibleAvatar(element.getPlayerId())) {
            graphics.pose().translate(-12, 0, 0);
        }
    }
}
