package the_four_primitives_and_weapons.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.DamageCommand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import the_four_primitives_and_weapons.damage.ElementalCommandDamageSource;

/** Preserve vanilla /damage syntax, including at/by/from, while tagging this mod's damage types. */
@Mixin(DamageCommand.class)
public final class ElementalDamageCommandMixin {
    @Redirect(method = "damage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean elementalCommandHit(Entity receiver, DamageSource damage, float amount,
            CommandSourceStack command, Entity target, float requestedAmount, DamageSource original) {
        return receiver.hurt(ElementalCommandDamageSource.fromVanillaCommand(damage, command.getEntity()), amount);
    }
}
