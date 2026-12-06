package the_four_primitives_and_weapons.rune;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;

/** Minecraft adapter: get one sensor value, choose an effect, then apply it on the server. */
@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class RuneHitHandler {
    private static final String WET_UNTIL = "maw_rune_wet_until";
    private static final String WET_DIMENSION = "maw_rune_wet_dimension";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)
                || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || event.getSource().getDirectEntity() != player
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || event.getAmount() <= 0 || !Float.isFinite(event.getAmount())) return;
        var weapon = player.getMainHandItem();
        if (!weapon.is(TheFourPrimitivesAndWeaponsModItems.IRON_KATANA.get())
                || weapon.getTag() == null || !weapon.getTag().getBoolean("maw_lisp_rune")) return;

        var target = event.getEntity();
        var data = target.getPersistentData();
        long now = level.getGameTime();
        String dimension = level.dimension().location().toString();
        boolean markedWet = dimension.equals(data.getString(WET_DIMENSION))
                && data.getLong(WET_UNTIL) > now;
        RuneScript.Effect effect = RuneReloadListener.current().onHit(target.isInWaterOrRain() || markedWet);
        double scaled = event.getAmount() * effect.damageScale();
        if (!Double.isFinite(scaled) || scaled > Float.MAX_VALUE) return;
        // Scale this damage event rather than hurt() again: no recursive hit events.
        event.setAmount((float) scaled);
        if (effect.wetTicks() > 0) {
            data.putLong(WET_UNTIL, now + effect.wetTicks());
            data.putString(WET_DIMENSION, dimension);
            level.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + target.getBbHeight() * .5,
                    target.getZ(), 12, .3, .3, .3, .02);
        }
        if (effect.discharge()) {
            data.remove(WET_UNTIL);
            data.remove(WET_DIMENSION);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * .5,
                    target.getZ(), 16, .3, .3, .3, .03);
            level.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, .6F, 1.5F);
        }
    }
}
