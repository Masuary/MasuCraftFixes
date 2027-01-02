package com.masuary.masucraftfixes.health;

import com.masuary.masucraftfixes.MasuCraftFixes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class NonFiniteHealthGuard {

    private static final float DEFAULT_MAX_HEALTH = 20.0F;
    static final float MAX_SAFE_HURT_DAMAGE = Float.MAX_VALUE / 32.0F;
    private static final long WARN_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(10);

    private static final AtomicLong nonFiniteHealthBlocked = new AtomicLong();
    private static final AtomicLong nonFiniteAbsorptionBlocked = new AtomicLong();
    private static final AtomicLong nonFiniteDamageBlocked = new AtomicLong();
    private static final AtomicLong nonFiniteHealBlocked = new AtomicLong();

    private static final AtomicLong lastHealthWarnNanos = new AtomicLong();
    private static final AtomicLong lastAbsorptionWarnNanos = new AtomicLong();
    private static final AtomicLong lastDamageWarnNanos = new AtomicLong();
    private static final AtomicLong lastHealWarnNanos = new AtomicLong();

    static float sanitizeMaxHealth(float maxHealth) {
        return Float.isFinite(maxHealth) && maxHealth > 0.0F ? maxHealth : DEFAULT_MAX_HEALTH;
    }

    static float sanitizeHealthValue(float requested, float current, float maxHealth, boolean initialLoad) {
        if (Float.isFinite(requested)) {
            return requested;
        }
        float safeMax = sanitizeMaxHealth(maxHealth);
        if (requested == Float.NEGATIVE_INFINITY) {
            return 0.0F;
        }
        if (requested == Float.POSITIVE_INFINITY) {
            return safeMax;
        }
        if (!initialLoad && Float.isFinite(current)) {
            return current <= 0.0F ? 0.0F : Math.min(current, safeMax);
        }
        return safeMax;
    }

    static float sanitizeAbsorptionValue(float requested) {
        return Float.isFinite(requested) ? requested : 0.0F;
    }

    static float sanitizeDamageAmount(float amount) {
        if (Float.isFinite(amount)) {
            return amount;
        }
        if (amount == Float.POSITIVE_INFINITY) {
            return Float.MAX_VALUE;
        }
        return 0.0F;
    }

    // Only clamp below Float.MAX_VALUE when vanilla Resistance scaling (f * 20) can actually overflow.
    private static boolean isScaledByResistance(LivingEntity entity, DamageSource source) {
        return entity != null && source != null
                && !source.isBypassMagic()
                && source != DamageSource.OUT_OF_WORLD
                && entity.hasEffect(MobEffects.DAMAGE_RESISTANCE);
    }

    static float sanitizeHurtDamageAmount(float amount, boolean scaledByResistance) {
        if (shouldCancelDamage(amount)) {
            return 0.0F;
        }
        float ceiling = scaledByResistance ? MAX_SAFE_HURT_DAMAGE : Float.MAX_VALUE;
        return Math.min(amount, ceiling);
    }

    static boolean shouldCancelDamage(float rawAmount) {
        return Float.isNaN(rawAmount) || rawAmount == Float.NEGATIVE_INFINITY;
    }

    static float sanitizeHealAmount(float amount, float maxHealth) {
        if (Float.isFinite(amount)) {
            return amount;
        }
        if (amount == Float.POSITIVE_INFINITY) {
            return sanitizeMaxHealth(maxHealth);
        }
        return 0.0F;
    }

    static boolean shouldCancelHeal(float rawAmount) {
        return Float.isNaN(rawAmount) || rawAmount == Float.NEGATIVE_INFINITY;
    }

    public static float sanitizeSetHealth(LivingEntity entity, float requested) {
        float resolved = sanitizeHealthValue(requested, entity.getHealth(), entity.getMaxHealth(), entity.tickCount == 0);
        nonFiniteHealthBlocked.incrementAndGet();
        warnThrottled(lastHealthWarnNanos, "setHealth", entity, requested, resolved);
        return resolved;
    }

    public static float sanitizeSetAbsorption(LivingEntity entity, float requested) {
        float resolved = sanitizeAbsorptionValue(requested);
        nonFiniteAbsorptionBlocked.incrementAndGet();
        warnThrottled(lastAbsorptionWarnNanos, "setAbsorptionAmount", entity, requested, resolved);
        return resolved;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLivingAttack(LivingAttackEvent event) {
        float raw = event.getAmount();
        if (shouldCancelDamage(raw)) {
            event.setCanceled(true);
            nonFiniteDamageBlocked.incrementAndGet();
            warnThrottled(lastDamageWarnNanos, "LivingAttackEvent", event.getEntityLiving(), raw, 0.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingHurt(LivingHurtEvent event) {
        float raw = event.getAmount();
        LivingEntity entity = event.getEntityLiving();
        boolean scaledByResistance = isScaledByResistance(entity, event.getSource());
        if (!Float.isFinite(raw) || (scaledByResistance && raw > MAX_SAFE_HURT_DAMAGE)) {
            if (shouldCancelDamage(raw)) {
                event.setAmount(0.0F);
                event.setCanceled(true);
                nonFiniteDamageBlocked.incrementAndGet();
                warnThrottled(lastDamageWarnNanos, "LivingHurtEvent", entity, raw, 0.0F);
            } else {
                float clamped = sanitizeHurtDamageAmount(raw, scaledByResistance);
                event.setAmount(clamped);
                nonFiniteDamageBlocked.incrementAndGet();
                warnThrottled(lastDamageWarnNanos, "LivingHurtEvent", entity, raw, clamped);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingDamage(LivingDamageEvent event) {
        float raw = event.getAmount();
        if (!Float.isFinite(raw)) {
            if (shouldCancelDamage(raw)) {
                event.setAmount(0.0F);
                event.setCanceled(true);
                nonFiniteDamageBlocked.incrementAndGet();
                warnThrottled(lastDamageWarnNanos, "LivingDamageEvent", event.getEntityLiving(), raw, 0.0F);
            } else {
                float clamped = sanitizeDamageAmount(raw);
                event.setAmount(clamped);
                nonFiniteDamageBlocked.incrementAndGet();
                warnThrottled(lastDamageWarnNanos, "LivingDamageEvent", event.getEntityLiving(), raw, clamped);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingHeal(LivingHealEvent event) {
        float raw = event.getAmount();
        if (!Float.isFinite(raw)) {
            LivingEntity entity = event.getEntityLiving();
            if (shouldCancelHeal(raw)) {
                event.setAmount(0.0F);
                event.setCanceled(true);
                nonFiniteHealBlocked.incrementAndGet();
                warnThrottled(lastHealWarnNanos, "LivingHealEvent", entity, raw, 0.0F);
            } else {
                float maxHealth = entity == null ? DEFAULT_MAX_HEALTH : entity.getMaxHealth();
                float clamped = sanitizeHealAmount(raw, maxHealth);
                event.setAmount(clamped);
                nonFiniteHealBlocked.incrementAndGet();
                warnThrottled(lastHealWarnNanos, "LivingHealEvent", entity, raw, clamped);
            }
        }
    }

    public static String statusSummary() {
        return "Non-finite guards blocked since start: health=" + nonFiniteHealthBlocked.get()
                + " absorption=" + nonFiniteAbsorptionBlocked.get()
                + " damage=" + nonFiniteDamageBlocked.get()
                + " heal=" + nonFiniteHealBlocked.get();
    }

    static void resetCountersForTests() {
        nonFiniteHealthBlocked.set(0L);
        nonFiniteAbsorptionBlocked.set(0L);
        nonFiniteDamageBlocked.set(0L);
        nonFiniteHealBlocked.set(0L);
        lastHealthWarnNanos.set(0L);
        lastAbsorptionWarnNanos.set(0L);
        lastDamageWarnNanos.set(0L);
        lastHealWarnNanos.set(0L);
    }

    private static void warnThrottled(AtomicLong throttle, String hook, LivingEntity entity, float rawValue, float resolvedValue) {
        long now = System.nanoTime();
        long previous = throttle.get();
        if (previous != 0L && now - previous < WARN_INTERVAL_NANOS) {
            return;
        }
        if (throttle.compareAndSet(previous, now)) {
            String entityLabel = entity == null ? "null" : entity.getName().getString() + " (" + entity.getType() + ")";
            MasuCraftFixes.LOGGER.warn("Blocked non-finite or overflow-prone {}={} -> {} for {}", hook, rawValue, resolvedValue, entityLabel);
        }
    }
}
