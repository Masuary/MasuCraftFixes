package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.vault.VaultSnapshotLookup;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import iskallia.vault.command.OpenVaultSnapshotCommand;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OpenVaultSnapshotCommand.class, remap = false)
public class OpenVaultSnapshotCommandMixin {

    @Inject(method = "open", at = @At("HEAD"), cancellable = true)
    private void openIndexed(CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) throws CommandSyntaxException {
        cir.setReturnValue(VaultSnapshotLookup.handleOpen(context));
    }

    @Inject(method = "list", at = @At("HEAD"), cancellable = true)
    private void listIndexed(CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) throws CommandSyntaxException {
        cir.setReturnValue(VaultSnapshotLookup.handleList(context));
    }
}
