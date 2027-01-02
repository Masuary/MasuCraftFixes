package com.masuary.masucraftfixes.mixin;

import com.masuary.masucraftfixes.health.NonFiniteHealthGuard;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @ModifyVariable(method = "setHealth", at = @At("HEAD"), argsOnly = true)
    private float masucraftfixes$sanitizeHealth(float health) {
        if (Float.isFinite(health)) {
            return health;
        }
        return NonFiniteHealthGuard.sanitizeSetHealth((LivingEntity) (Object) this, health);
    }

    @ModifyVariable(method = "setAbsorptionAmount", at = @At("HEAD"), argsOnly = true)
    private float masucraftfixes$sanitizeAbsorption(float amount) {
        if (Float.isFinite(amount)) {
            return amount;
        }
        return NonFiniteHealthGuard.sanitizeSetAbsorption((LivingEntity) (Object) this, amount);
    }
}
