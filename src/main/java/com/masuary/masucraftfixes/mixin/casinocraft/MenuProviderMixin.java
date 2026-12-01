package com.masuary.masucraftfixes.mixin.casinocraft;

import com.masuary.masucraftfixes.casinocraft.CasinoCraftAudit;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mod.casinocraft.menu.MenuProvider", remap = false)
public abstract class MenuProviderMixin {

    @Inject(method = "m_7208_", at = @At("RETURN"))
    private void auditAdminMenuOpened(int windowId, Inventory playerInventory, Player player,
                                      CallbackInfoReturnable<AbstractContainerMenu> callbackInfo) {
        CasinoCraftAudit.onAdminMenuOpened(player, callbackInfo.getReturnValue(), this);
    }
}
