package com.masuary.masucraftfixes.mixin.casinocraft;

import com.masuary.masucraftfixes.casinocraft.CasinoCraftAudit;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mod.casinocraft.blockentity.BlockEntityMachine", remap = false)
public abstract class BlockEntityMachineMixin {

    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void snapshotTableBeforeTick(Level level, BlockPos position, BlockState state, @Coerce Object table,
                                                CallbackInfo callbackInfo) {
        CasinoCraftAudit.beforeTableTick(level, position, table);
    }

    @Inject(method = "serverTick", at = @At("RETURN"))
    private static void auditTableWithdrawalAfterTick(Level level, BlockPos position, BlockState state, @Coerce Object table,
                                                      CallbackInfo callbackInfo) {
        CasinoCraftAudit.afterTableTick(level, position, table);
    }
}
