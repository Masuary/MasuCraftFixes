package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.health.NonFiniteHealthGuard;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Player overrides setAbsorptionAmount without calling super.
@Mixin(Player.class)
public abstract class PlayerMixin {

    @ModifyVariable(method = "setAbsorptionAmount", at = @At("HEAD"), argsOnly = true)
    private float masucraftfixes$sanitizePlayerAbsorption(float amount) {
        if (Float.isFinite(amount)) {
            return amount;
        }
        return NonFiniteHealthGuard.sanitizeSetAbsorption((Player) (Object) this, amount);
    }
}
