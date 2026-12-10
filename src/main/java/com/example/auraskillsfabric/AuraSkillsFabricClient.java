package com.example.auraskillsfabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class AuraSkillsFabricClient implements ClientModInitializer {
    private static KeyMapping openSkillsKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category cat = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("auraskillsfabric", "main")
        );
        openSkillsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.auraskillsfabric.open_skills",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                cat
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openSkillsKey.consumeClick()) {
                if (client.player != null) {
                    ClientPlayNetworking.send(new SkillsNetwork.SkillsActionPayload("open_ui", ""));
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(SkillsNetwork.OpenSkillsPayload.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().gui.screen() instanceof SkillsScreen existing) {
                    existing.updateData(payload);
                } else {
                    context.client().gui.setScreen(new SkillsScreen(payload));
                }
            });
        });
    }
}
