package the_four_primitives_and_weapons.surface;

import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** A shared feature: building IDs are discovered from datapacks, not hardcoded here. */
public final class SurfaceBuildingFeature extends Feature<NoneFeatureConfiguration> {
    public SurfaceBuildingFeature() { super(NoneFeatureConfiguration.CODEC); }
    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var dimension = context.level().getLevel().dimension().location();
        var eligible = SurfaceBuildings.current().values().stream()
                .filter(def -> def.natural() && def.dimension().equals(dimension)).toList();
        if (eligible.isEmpty()) return false;
        var definition = eligible.get(context.random().nextInt(eligible.size()));
        int x = (context.origin().getX() & ~15) + 8;
        int z = (context.origin().getZ() & ~15) + 8;
        try {
            var plan = SurfacePlacement.plan(context.level(), definition, x, z, context.random().nextDouble(), true);
            return plan.decision().spawn() && plan.decision().fits()
                    && SurfacePlacement.place(context.level(), plan, context.random());
        } catch (IllegalArgumentException rejectedSiteOrDefinition) {
            // Rejected terrain is normal during worldgen. Use the preview command to diagnose a definition.
            return false;
        }
    }
}
