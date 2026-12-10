package com.example.auraskillsfabric.mixin;

import com.example.auraskillsfabric.GamblingSkillTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Pseudo
@Mixin(targets = "com.example.randomoredrop.ModEconomy", remap = false)
public abstract class ModEconomyGamblingMixin {

    @Inject(method = "spendCents", at = @At("RETURN"), require = 0)
    private static void auraskills$onSpendCents(UUID uuid, long amountCents, CallbackInfoReturnable<Boolean> cir) {
        if (cir != null && Boolean.TRUE.equals(cir.getReturnValue())) {
            GamblingSkillTracker.onCoinsSpent(uuid, amountCents);
        }
    }

    @Inject(method = "addCents", at = @At("TAIL"), require = 0)
    private static void auraskills$onAddCents(UUID uuid, long deltaCents, CallbackInfo ci) {
        if (deltaCents > 0L) {
            GamblingSkillTracker.onCoinsWon(uuid, deltaCents);
        }
    }
}
