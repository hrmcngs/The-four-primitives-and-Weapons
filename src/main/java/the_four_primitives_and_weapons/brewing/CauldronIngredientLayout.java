package the_four_primitives_and_weapons.brewing;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared display positions and ray selection; the server never trusts a client-supplied item index. */
public final class CauldronIngredientLayout {
    private CauldronIngredientLayout() {}
    public static Vec3 position(BlockPos pos,List<ItemStack> items,int index,double surface,float angle) {
        var item=items.get(index).getItem();
        String id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
        int duplicate=0; for(int i=0;i<index;i++) if(items.get(i).is(item)) duplicate++;
        // Item-derived anchors survive insertions, removals and recipe-order changes.
        double anchor=Math.floorMod(id.hashCode(),36000)/100.0+duplicate*137.507764;
        double orbit=Math.toRadians(anchor+angle), radius=.19;
        return new Vec3(pos.getX()+.5+Math.sin(orbit)*radius,pos.getY()+surface+.02,pos.getZ()+.5+Math.cos(orbit)*radius);
    }
    public static java.util.Optional<Vec3> ingredientHit(BlockPos pos,List<ItemStack> items,int index,double surface,float angle,Vec3 start,Vec3 end) {
        if(index<0 || index>=items.size() || items.get(index).isEmpty()) return java.util.Optional.empty();
        var center=position(pos,items,index,surface,angle);
        return new AABB(center.x-.15,center.y-.04,center.z-.15,center.x+.15,center.y+.06,center.z+.15).clip(start,end);
    }
    public static Vec3 rodPoint(BlockPos pos,float angle,double height) {
        double yaw=Math.toRadians(angle),tilt=Math.toRadians(12);
        double y=height*.85*Math.cos(tilt), z=-height*.85*Math.sin(tilt);
        return new Vec3(pos.getX()+.5+Math.sin(yaw)*(.27+z),pos.getY()+.27+y,pos.getZ()+.5+Math.cos(yaw)*(.27+z));
    }
    public static java.util.Optional<Vec3> rodHit(BlockPos pos,float angle,Vec3 start,Vec3 end) {
        var localStart=rodLocal(pos,angle,start); var localEnd=rodLocal(pos,angle,end);
        var hit=new AABB(-.085,-.025,-.085,.085,1.525,.085).clip(localStart,localEnd);
        if(hit.isEmpty()) return java.util.Optional.empty();
        double length=localStart.distanceTo(localEnd);
        if(length<1e-9) return java.util.Optional.empty();
        return java.util.Optional.of(start.lerp(end,localStart.distanceTo(hit.get())/length));
    }
    private static Vec3 rodLocal(BlockPos pos,float angle,Vec3 point) {
        double yaw=Math.toRadians(angle),tilt=Math.toRadians(12);
        double x=point.x-pos.getX()-.5-Math.sin(yaw)*.27,y=point.y-pos.getY()-.27,z=point.z-pos.getZ()-.5-Math.cos(yaw)*.27;
        double rx=Math.cos(yaw)*x-Math.sin(yaw)*z, rz=Math.sin(yaw)*x+Math.cos(yaw)*z;
        return new Vec3(rx/.85,(Math.cos(tilt)*y-Math.sin(tilt)*rz)/.85,(Math.sin(tilt)*y+Math.cos(tilt)*rz)/.85);
    }
    public static boolean targetsRod(BlockPos pos,boolean rod,List<ItemStack> items,double surface,float angle,Vec3 start,Vec3 end) {
        if(!rod) return false;
        var hit=rodHit(pos,angle,start,end); if(hit.isEmpty()) return false;
        int index=pick(pos,items,surface,angle,start,end);
        var ingredient=ingredientHit(pos,items,index,surface,angle,start,end);
        return ingredient.isEmpty() || start.distanceToSqr(hit.get())<=start.distanceToSqr(ingredient.get());
    }
    public static int pick(BlockPos pos,List<ItemStack> items,double surface,float angle,Vec3 start,Vec3 end) {
        int selected=-1; double closest=Double.POSITIVE_INFINITY;
        for(int i=0;i<items.size();i++) {
            if(items.get(i).isEmpty()) continue;
            var hit=ingredientHit(pos,items,i,surface,angle,start,end);
            if(hit.isPresent() && start.distanceToSqr(hit.get())<closest) { closest=start.distanceToSqr(hit.get()); selected=i; }
        }
        return selected;
    }
}
