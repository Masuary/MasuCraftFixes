package com.masuary.masucraftfixes.health;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NonFiniteHealthGuardTest {

    @BeforeEach
    void reset() {
        NonFiniteHealthGuard.resetCountersForTests();
    }

    @Test
    void sanitizeMaxHealthValidatesPositiveFinite() {
        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeMaxHealth(40.5F));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeMaxHealth(0.0F));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeMaxHealth(-1.0F));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeMaxHealth(Float.NaN));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeMaxHealth(Float.POSITIVE_INFINITY));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeMaxHealth(Float.NEGATIVE_INFINITY));
    }

    @Test
    void sanitizeHealthValueHandlesFiniteNaNInfinityAndDeadEntities() {
        assertEquals(18.5F, NonFiniteHealthGuard.sanitizeHealthValue(18.5F, 10.0F, 40.5F, false));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHealthValue(0.0F, 10.0F, 40.5F, false));

        assertEquals(15.0F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, 15.0F, 40.5F, false));
        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, 60.0F, 40.5F, false));
        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, 15.0F, 40.5F, true));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, 0.0F, 40.5F, false));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, -2.0F, 40.5F, false));
        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, 0.0F, 40.5F, true));
        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, Float.NaN, 40.5F, false));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NaN, Float.NaN, 0.0F, false));

        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeHealthValue(Float.POSITIVE_INFINITY, 15.0F, 40.5F, false));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeHealthValue(Float.POSITIVE_INFINITY, 15.0F, Float.NaN, false));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHealthValue(Float.NEGATIVE_INFINITY, 15.0F, 40.5F, false));
    }

    @Test
    void sanitizeAbsorptionValueReplacesNonFiniteWithZero() {
        assertEquals(6.25F, NonFiniteHealthGuard.sanitizeAbsorptionValue(6.25F));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeAbsorptionValue(0.0F));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeAbsorptionValue(Float.NaN));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeAbsorptionValue(Float.POSITIVE_INFINITY));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeAbsorptionValue(Float.NEGATIVE_INFINITY));
    }

    @Test
    void damageSanitizationKeepsPositiveInfinityLethalAndCancelsNaNOrNegativeInfinity() {
        assertEquals(12.0F, NonFiniteHealthGuard.sanitizeDamageAmount(12.0F));
        assertEquals(Float.MAX_VALUE, NonFiniteHealthGuard.sanitizeDamageAmount(Float.POSITIVE_INFINITY));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeDamageAmount(Float.NaN));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeDamageAmount(Float.NEGATIVE_INFINITY));

        assertFalse(NonFiniteHealthGuard.shouldCancelDamage(12.0F));
        assertFalse(NonFiniteHealthGuard.shouldCancelDamage(Float.POSITIVE_INFINITY));
        assertTrue(NonFiniteHealthGuard.shouldCancelDamage(Float.NaN));
        assertTrue(NonFiniteHealthGuard.shouldCancelDamage(Float.NEGATIVE_INFINITY));
    }

    @Test
    void hurtDamageSanitizationPreventsResistanceOverflowWithoutClampingKill() {
        float safeMax = NonFiniteHealthGuard.MAX_SAFE_HURT_DAMAGE;
        assertEquals(12.0F, NonFiniteHealthGuard.sanitizeHurtDamageAmount(12.0F, false));
        assertEquals(12.0F, NonFiniteHealthGuard.sanitizeHurtDamageAmount(12.0F, true));
        assertEquals(Float.MAX_VALUE, NonFiniteHealthGuard.sanitizeHurtDamageAmount(Float.POSITIVE_INFINITY, false));
        assertEquals(safeMax, NonFiniteHealthGuard.sanitizeHurtDamageAmount(Float.POSITIVE_INFINITY, true));
        assertEquals(Float.MAX_VALUE, NonFiniteHealthGuard.sanitizeHurtDamageAmount(Float.MAX_VALUE, false));
        assertEquals(safeMax, NonFiniteHealthGuard.sanitizeHurtDamageAmount(Float.MAX_VALUE, true));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHurtDamageAmount(Float.NaN, false));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHurtDamageAmount(Float.NEGATIVE_INFINITY, true));
    }

    @Test
    void healSanitizationClampsPositiveInfinityAndCancelsNaNOrNegativeInfinity() {
        assertEquals(4.0F, NonFiniteHealthGuard.sanitizeHealAmount(4.0F, 40.5F));
        assertEquals(40.5F, NonFiniteHealthGuard.sanitizeHealAmount(Float.POSITIVE_INFINITY, 40.5F));
        assertEquals(20.0F, NonFiniteHealthGuard.sanitizeHealAmount(Float.POSITIVE_INFINITY, -3.0F));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHealAmount(Float.NaN, 40.5F));
        assertEquals(0.0F, NonFiniteHealthGuard.sanitizeHealAmount(Float.NEGATIVE_INFINITY, 40.5F));

        assertFalse(NonFiniteHealthGuard.shouldCancelHeal(4.0F));
        assertFalse(NonFiniteHealthGuard.shouldCancelHeal(Float.POSITIVE_INFINITY));
        assertTrue(NonFiniteHealthGuard.shouldCancelHeal(Float.NaN));
        assertTrue(NonFiniteHealthGuard.shouldCancelHeal(Float.NEGATIVE_INFINITY));
    }

    @Test
    void statusSummaryReportsZeroCountersAfterReset() {
        assertEquals(
                "Non-finite guards blocked since start: health=0 absorption=0 damage=0 heal=0",
                NonFiniteHealthGuard.statusSummary()
        );
    }
}
