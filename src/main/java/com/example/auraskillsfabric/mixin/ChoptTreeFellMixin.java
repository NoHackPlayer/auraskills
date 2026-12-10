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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mod.chopt.TreeChopper", remap = false)
public abstract class ChoptTreeFellMixin {

    /**
     * 當 Chopt 的 beforeBreak 攔截原木破壞（轉為漸進式砍樹 / 樹樁削減）時，
     * 確保玩家每次揮斧砍樹都有獲得伐木經驗與幸運雙倍掉落判定；
     * 若當下啟用了 AuraSkills 的「連鎖伐木（Treecapitator）」主動技，則直接整棵砍倒！
     */
    @Inject(method = "beforeBreak", at = @At("RETURN"), require = 0)
    private static void auraskills$onChoptBeforeBreak(
            Level level,
            Player player,
            BlockPos pos,
            BlockState state,
            Object blockEntity,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (cir == null || cir.getReturnValueZ()) {
            // 若回傳 true 代表交由原版正常破壞，SkillsEvents 的 PlayerBlockBreakEvents.AFTER 會自動處理
            return;
        }
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp && state != null && state.is(BlockTags.LOGS)) {
            SkillsEvents.onChoptLogsFelled(sl, sp, pos, state, 1);
        }
    }
}
