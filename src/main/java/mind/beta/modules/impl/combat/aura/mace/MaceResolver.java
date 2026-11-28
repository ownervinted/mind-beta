

package mind.beta.modules.impl.combat.aura.mace;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.MaceItem;
import net.minecraft.util.math.Vec3d;
import mind.beta.IMinecraft;
import mind.beta.modules.impl.combat.aura.RotationConfig;
import mind.beta.modules.impl.combat.aura.attack.AttackExecutor;
import mind.beta.modules.impl.combat.aura.target.TargetSelector;
import mind.beta.modules.module.setting.implement.BooleanSetting;
import mind.beta.modules.module.setting.implement.SliderSettings;

public final class MaceResolver implements IMinecraft {
    private final BooleanSetting maceOnFall;
    private final MacePredictor predictor;
    private final MaceTargeting targeting;

    public MaceResolver(BooleanSetting maceOnFall, SliderSettings attackRange) {
        this.maceOnFall = maceOnFall;
        predictor = new MacePredictor(maceOnFall, attackRange);
        targeting = new MaceTargeting(this, predictor, attackRange);
    }

    public MacePredictor getPredictor() { return predictor; }
    public MaceTargeting getTargeting() { return targeting; }

    public boolean isVanillaSmashReady() {
        return mc.player != null && MaceItem.shouldDealAdditionalDamage(mc.player);
    }

    public boolean canSmash() { return isVanillaSmashReady(); }
    public boolean isForcedSmashReady() { return isVanillaSmashReady(); }
    public boolean isTargetingPhase() { return maceOnFall.isValue() && isVanillaSmashReady(); }
    public boolean canPreSwapNow() { return isVanillaSmashReady(); }

    public float getSearchRangeBonus() {
        return targeting.getSearchRangeBonus();
    }

    public void resolve(TargetSelector selector, TargetSelector.EntityFilter filter) {
        targeting.resolve(selector, filter);
    }

    public boolean isSmashCandidate(LivingEntity entity) {
        return targeting.isSmashCandidate(entity);
    }

    public boolean canReachForcedMaceTarget(
            AttackExecutor.AttackPerpetratorConfigurable config
    ) {
        return targeting.canReachForcedMaceTarget(config);
    }

    public RotationConfig resolveRotationConfig(
            RotationConfig normal,
            LivingEntity target
    ) {
        return targeting.resolveRotationConfig(normal, target);
    }

    public boolean shouldBoostRotation(LivingEntity target) {
        return targeting.shouldBoostRotation(target);
    }

    public boolean canPreSwapForTarget(LivingEntity target) {
        return targeting.canPreSwapForTarget(target);
    }

    public Vec3d resolveAimPoint(LivingEntity target, Vec3d fallback) {
        return targeting.resolveAimPoint(target, fallback);
    }

    public double targetDistanceSq(LivingEntity entity) {
        return targeting.targetDistanceSq(entity);
    }

    public double getDebugSafeRange(LivingEntity target) {
        return targeting.getDebugSafeRange(target);
    }

    public double getDebugTargetDistance(LivingEntity target) {
        return targeting.getDebugTargetDistance(target);
    }

    public boolean isDebugTargetInSafeReach(LivingEntity target) {
        return targeting.isDebugTargetInSafeReach(target);
    }

    public boolean isDebugRotationAligned(LivingEntity target) {
        return targeting.isDebugRotationAligned(target);
    }

    public double getDebugClosingSpeed(LivingEntity target) {
        return targeting.getDebugClosingSpeed(target);
    }

    public double getDebugContactTick(LivingEntity target) {
        return targeting.getDebugContactTick(target);
    }
}
