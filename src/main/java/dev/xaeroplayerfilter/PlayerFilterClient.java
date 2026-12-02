package dev.xaeroplayerfilter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class PlayerFilterClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PlayerFilters.load();
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("xaeroplayerfilter", "players"));
        var key = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.xaeroplayerfilter.open", InputConstants.KEY_F7, category)
        );
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            TrackedPlayerModels.tick(client);
            while (key.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new PlayerFilterScreen(null));
                }
            }
        });
    }
}
