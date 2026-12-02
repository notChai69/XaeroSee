package dev.xaeroplayerfilter.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import dev.xaeroplayerfilter.DistantAvatarStates;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Shadow @Final private FeatureRenderDispatcher featureRenderDispatcher;
    @Shadow @Final private EntityRenderDispatcher entityRenderDispatcher;
    @Shadow @Final private GameRenderer gameRenderer;
    @Shadow @Final private LevelRenderState levelRenderState;

    @Inject(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;close()V",
        shift = At.Shift.AFTER))
    private void drawDistantPlayers(GraphicsResourceAllocator allocator, boolean outline, CameraRenderState camera,
                                    GpuBufferSlice fog, Vector4f fogColor, boolean sky, boolean debug,
                                    CallbackInfo callback) {
        var avatars = ((DistantAvatarStates) levelRenderState).xaerosee$distantAvatars();
        if (avatars.isEmpty()) {
            return;
        }

        var shaderFog = RenderSystem.getShaderFog();
        var modelView = RenderSystem.getModelViewStack();
        var noFog = ((GameRendererAccessor) gameRenderer).xaerosee$fogRenderer().getBuffer(FogRenderer.FogMode.NONE);

        modelView.pushMatrix().mul(camera.viewRotationMatrix);
        try {
            RenderSystem.setShaderFog(noFog);
            var submits = new SubmitNodeStorage();
            var pose = new PoseStack();
            for (var avatar : avatars) {
                entityRenderDispatcher.submit(avatar, camera, avatar.x - camera.pos.x, avatar.y - camera.pos.y,
                    avatar.z - camera.pos.z, pose, submits);
            }
            var target = gameRenderer.mainRenderTarget();
            var pass = RenderPassDescriptor.builder(() -> "XaeroSee distant players")
                .withColorAttachment(target.getColorTextureView())
                .withDepthAttachment(target.getDepthTextureView())
                .build();
            try (var frame = featureRenderDispatcher.prepareFrame(submits);
                 var renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(pass)) {
                RenderSystem.bindDefaultUniforms(renderPass);
                FeatureRenderDispatcher.renderAllFeatures(renderPass, frame);
            }
        } finally {
            RenderSystem.setShaderFog(shaderFog);
            modelView.popMatrix();
        }
    }
}
