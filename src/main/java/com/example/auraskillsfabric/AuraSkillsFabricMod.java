package com.example.auraskillsfabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

public class AuraSkillsFabricMod implements ModInitializer {
    public static final String MOD_ID = "auraskillsfabric";

    @Override
    public void onInitialize() {
        SkillsNetwork.registerCommon();
        SkillsEvents.register();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SkillsManager.load(server);
            GamblingSkillTracker.bindServer(server);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            SkillsManager.save();
            SkillBossBarManager.clearAll();
            GamblingSkillTracker.clear();
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("skills").executes(ctx -> {
                if (ctx.getSource().getEntity() instanceof ServerPlayer sp) {
                    SkillsNetwork.sendSkillsScreen(sp, "");
                }
                return 1;
            }));
        });
    }
}
