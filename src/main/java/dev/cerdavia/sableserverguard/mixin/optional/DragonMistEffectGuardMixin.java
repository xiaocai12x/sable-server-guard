package dev.cerdavia.sableserverguard.mixin.optional;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional safeguard (disabled by default: {@code optionalGuards.artOfForgingDragonMistGuard = false}) that
 * stops {@code Art of Forging}'s {@code DragonMistEffect} from recursively spawning new {@link AreaEffectCloud}
 * entities when an existing {@code AreaEffectCloud} (with {@code owner == attacker}) deals {@code MobEffects.HARM}
 * ({@code DamageTypes.INDIRECT_MAGIC}) to a living target.
 * <p>
 * Direct melee attacks and ranged projectile hits remain unaffected.
 */
@Pseudo
@Mixin(
        targets = "net.acetheeldritchking.art_of_forging.effects.DragonMistEffect",
        priority = 1100,
        remap = false
)
public abstract class DragonMistEffectGuardMixin {
    @Inject(
            method = "onLivingIncomingDamageEvent(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void sableGuard$blockAreaEffectCloudRecursion(
            final LivingIncomingDamageEvent event,
            final CallbackInfo ci
    ) {
        if (event == null || !ConfigManager.get().artOfForgingDragonMistGuard()) {
            return;
        }
        final LivingEntity target = event.getEntity();
        if (target == null || target.isDeadOrDying()) {
            ci.cancel();
            return;
        }
        final DamageSource source = event.getSource();
        if (source == null
                || source.getDirectEntity() instanceof AreaEffectCloud
                || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypes.MAGIC)
                || (source.getDirectEntity() == null && !source.isDirect())) {
            GuardDiagnostics.recordDragonMistRecursionBlock();
            GuardDiagnostics.warnLimited(
                    "dragon_mist_recursion:" + (source == null ? "null" : source.getMsgId()),
                    "Blocked recursive DragonMistEffect trigger from indirect/cloud damage (source={}, direct={}, target={})",
                    source == null ? "null" : source.getMsgId(),
                    source == null || source.getDirectEntity() == null
                            ? "null"
                            : source.getDirectEntity().getType().toShortString(),
                    target.getType().toShortString()
            );
            ci.cancel();
        }
    }
}
