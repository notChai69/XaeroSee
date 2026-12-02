package dev.xaeroplayerfilter.mixin;

import dev.xaeroplayerfilter.DistantAvatarStates;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(LevelRenderState.class)
abstract class LevelRenderStateMixin implements DistantAvatarStates {
    @Unique private final List<AvatarRenderState> xaerosee$distantAvatars = new ArrayList<>();

    @Override
    public List<AvatarRenderState> xaerosee$distantAvatars() {
        return xaerosee$distantAvatars;
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void resetDistantAvatars(CallbackInfo callback) {
        xaerosee$distantAvatars.clear();
    }
}
