package com.example.auraskillsfabric.mixin;

import com.example.auraskillsfabric.SkillsEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mod.chopt.TreeChopper", remap = false)
public abstract class ChoptTreeFellMixin {

    @Unique
    private static final ThreadLocal<Integer> AURASKILLS$CHOPT_BROKEN_IN_CALL = ThreadLocal.withInitial(() -> 0);

    @Unique
    private static final ThreadLocal<BlockState> AURASKILLS$CHOPT_LAST_LOG_STATE = ThreadLocal.withInitial(() -> null);

    @Inject(method = "beforeBreak", at = @At("HEAD"), require = 0)
    private static void auraskills$beforeBreakHead(
            Level level,
            Player player,
            BlockPos pos,
            BlockState state,
            Object blockEntity,
            CallbackInfoReturnable<Boolean> cir
    ) {
        AURASKILLS$CHOPT_BROKEN_IN_CALL.set(0);
        AURASKILLS$CHOPT_LAST_LOG_STATE.set((state != null && state.is(BlockTags.LOGS)) ? state : null);
    }

    @Inject(method = "beforeBreak", at = @At("RETURN"), require = 0)
    private static void auraskills$beforeBreakReturn(
            Level level,
            Player player,
            BlockPos pos,
            BlockState state,
            Object blockEntity,
            CallbackInfoReturnable<Boolean> cir
    ) {
        int extraBroken = AURASKILLS$CHOPT_BROKEN_IN_CALL.get();
        BlockState logState = AURASKILLS$CHOPT_LAST_LOG_STATE.get();
        AURASKILLS$CHOPT_BROKEN_IN_CALL.set(0);
        AURASKILLS$CHOPT_LAST_LOG_STATE.set(null);

        if (extraBroken > 0 && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            // Note: the 1st broken log already triggers PlayerBlockBreakEvents.AFTER (4.0 XP),
            // so award extraBroken logs here so every single felled log in Chopt gives full XP & luck drops!
            SkillsEvents.onChoptLogsFelled(sl, sp, pos, logState, extraBroken);
        }
    }

    @Inject(method = "fellSomeLogs", at = @At("RETURN"), require = 0)
    private static void auraskills$onFellSomeLogsReturn(
            Level level,
            Player player,
            Object session,
            int count,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (cir != null && cir.getReturnValueI() > 0) {
            AURASKILLS$CHOPT_BROKEN_IN_CALL.set(AURASKILLS$CHOPT_BROKEN_IN_CALL.get() + cir.getReturnValueI());
        }
    }

    @Inject(method = "chopRemainingWithDurability", at = @At("RETURN"), require = 0)
    private static void auraskills$onChopRemainingReturn(
            Level level,
            Player player,
            Object session,
            BlockPos pos,
            Object toolStack,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (cir != null && cir.getReturnValueI() > 0) {
            AURASKILLS$CHOPT_BROKEN_IN_CALL.set(AURASKILLS$CHOPT_BROKEN_IN_CALL.get() + cir.getReturnValueI());
        }
    }
}
