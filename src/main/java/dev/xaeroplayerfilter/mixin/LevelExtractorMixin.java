package dev.xaeroplayerfilter.mixin;

import dev.xaeroplayerfilter.DistantAvatarStates;
import dev.xaeroplayerfilter.TrackedPlayerModels;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Unique private final Projection xaerosee$longProjection = new Projection();
    @Unique private final Matrix4f xaerosee$longProjectionMatrix = new Matrix4f();

    @Inject(method = "extractVisibleEntities", at = @At("RETURN"))
    private void extractDistantPlayers(Camera camera, Frustum frustum, DeltaTracker deltaTracker,
                                       LevelRenderState renderState, CallbackInfo callback) {
        TrackedPlayerModels.extract(deltaTracker.getGameTimeDeltaPartialTick(false), renderState);
        if (!((DistantAvatarStates) renderState).xaerosee$distantAvatars().isEmpty()) {
            // Terrain, Voxy and the avatar pass must agree on the depth values in the shared target.
            // Keep the frame's FOV and leave chunk culling on the camera's original frustum.
            xaerosee$longProjection.setupPerspective(0.05f, 64_000_000, 70, 1, 1);
            var depth = xaerosee$longProjection.getMatrix(xaerosee$longProjectionMatrix);
            renderState.cameraRenderState.projectionMatrix.m22(depth.m22()).m32(depth.m32());
        }
    }
}
