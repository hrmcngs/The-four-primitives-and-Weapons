package the_four_primitives_and_weapons.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Geometry shared by skill hitboxes and their visual trails. */
public final class WeaponAttackGeometry {
    private WeaponAttackGeometry() {}

    public static boolean insideLane(LivingEntity target, Vec3 origin, Vec3 forward, Vec3 right,
                                     double minForward, double maxForward, double halfWidth, double height) {
        Vec3 offset = target.getBoundingBox().getCenter().subtract(origin);
        double front = offset.dot(forward);
        return front >= minForward && front <= maxForward
                && Math.abs(offset.dot(right)) <= halfWidth + target.getBbWidth() * .5
                && offset.y >= -.75 && offset.y <= height;
    }

    public static Vec3[] fanPoints(Vec3 look, Vec3 origin, double tilt, double scale) {
        Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
        Vec3[] points = new Vec3[3];
        for (int i = 0; i < 3; i++) {
            double side = (i - 1) * 2 * scale;
            points[i] = origin.add(look.scale(3 * scale)).add(right.scale(side)).add(0, 1.2 + (i - 1) * tilt, 0);
        }
        return points;
    }
}
