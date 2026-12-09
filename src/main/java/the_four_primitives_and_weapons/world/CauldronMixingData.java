package the_four_primitives_and_weapons.world;

import java.util.*;
import the_four_primitives_and_weapons.brewing.CauldronStirMotion;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** Installed stirrers and up to eight unfinished reactions, independent of finished contents. */
public final class CauldronMixingData extends SavedData {
    private record Portion(ItemStack item,boolean refundable,int mixedStirs) {}
    private static final class Batch {
        boolean rod;
        CauldronStirMotion motion=CauldronStirMotion.IDLE;
        final List<Portion> queue=new ArrayList<>();
        int stirs,heatTicks;
        long lastStir=-100,lastProcess=Long.MIN_VALUE;
    }
    private final Map<Long,Batch> batches=new HashMap<>();
    public static CauldronMixingData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(CauldronMixingData::load,CauldronMixingData::new,"tfp_cauldron_mixing");
    }
    public Set<Long> positions() { return Set.copyOf(batches.keySet()); }
    public boolean rod(BlockPos pos) { var b=batches.get(pos.asLong()); return b!=null && b.rod; }
    public List<ItemStack> ingredients(BlockPos pos) {
        var b=batches.get(pos.asLong()); return b==null ? List.of() : b.queue.stream().map(p -> p.item().copy()).toList();
    }
    public List<ItemStack> displayIngredients(BlockPos pos) {
        var b=batches.get(pos.asLong());
        return b==null ? List.of() : b.queue.stream().map(p -> p.mixedStirs()>0 ? ItemStack.EMPTY : p.item().copy()).toList();
    }
    public int reactionStirs(BlockPos pos) {
        var b=batches.get(pos.asLong());
        return b==null || b.queue.isEmpty() ? 0 : Math.max(b.stirs,b.queue.get(0).mixedStirs());
    }
    public boolean dissolve(BlockPos pos,List<Integer> indices) {
        var b=batches.get(pos.asLong()); if(b==null || b.stirs==0) return false;
        boolean changed=false;
        for(int i=0;i<b.queue.size();i++) {
            var p=b.queue.get(i); int mixed=indices.contains(i) ? Math.max(p.mixedStirs(),b.stirs) : 0;
            if(mixed==p.mixedStirs()) continue;
            b.queue.set(i,new Portion(p.item(),p.refundable(),mixed)); changed=true;
        }
        if(changed) setDirty(); return changed;
    }
    public boolean canTake(BlockPos pos,int index) {
        var b=batches.get(pos.asLong()); return b!=null && index>=0 && index<b.queue.size() && b.queue.get(index).mixedStirs()==0;
    }
    public ItemStack take(BlockPos pos,int index) {
        if(!canTake(pos,index)) return ItemStack.EMPTY;
        var b=batches.get(pos.asLong()); var p=b.queue.remove(index);
        b.stirs=0; b.heatTicks=0; prune(pos,b); setDirty(); return p.refundable() ? p.item().copy() : ItemStack.EMPTY;
    }
    public List<ItemStack> refunds(BlockPos pos) {
        var b=batches.get(pos.asLong()); return b==null ? List.of() : b.queue.stream().filter(p -> p.refundable() && p.mixedStirs()==0).map(p -> p.item().copy()).toList();
    }
    public ItemStack ingredient(BlockPos pos) { var b=batches.get(pos.asLong()); return b==null || b.queue.isEmpty() ? ItemStack.EMPTY : b.queue.get(0).item().copy(); }
    public boolean pending(BlockPos pos) { var b=batches.get(pos.asLong()); return b!=null && !b.queue.isEmpty(); }
    public int stirs(BlockPos pos) { var b=batches.get(pos.asLong()); return b==null ? 0 : b.stirs; }
    public int heatTicks(BlockPos pos) { var b=batches.get(pos.asLong()); return b==null ? 0 : b.heatTicks; }
    public CauldronStirMotion motion(BlockPos pos) { var b=batches.get(pos.asLong()); return b==null ? CauldronStirMotion.IDLE : b.motion; }
    public long lastStir(BlockPos pos) { var b=batches.get(pos.asLong()); return b==null ? -100 : b.lastStir; }
    public boolean refundable(BlockPos pos) { var b=batches.get(pos.asLong()); return b!=null && !b.queue.isEmpty() && b.queue.get(0).refundable(); }
    public boolean setRod(BlockPos pos,boolean rod) {
        if(rod(pos)==rod) return false;
        var b=batches.computeIfAbsent(pos.asLong(),key -> new Batch()); b.rod=rod;
        prune(pos,b); setDirty(); return true;
    }
    public boolean stage(BlockPos pos,List<ItemStack> ingredients,boolean refundable,List<Integer> order) {
        if(ingredients.isEmpty() || ingredients.stream().anyMatch(ItemStack::isEmpty)) return false;
        var existing=batches.get(pos.asLong()); var queue=new ArrayList<Portion>(existing==null ? List.of() : existing.queue);
        int size=queue.size()+ingredients.size();
        if(size>8 || order.size()!=size || new HashSet<>(order).size()!=size) return false;
        for(var ingredient:ingredients) { var copy=ingredient.copy(); copy.setCount(1); queue.add(new Portion(copy,refundable,0)); }
        for(int index:order) if(index<0 || index>=size) return false;
        var b=batches.computeIfAbsent(pos.asLong(),key -> new Batch()); b.queue.clear();
        for(int index:order) b.queue.add(queue.get(index));
        b.stirs=0; b.heatTicks=0; b.lastProcess=Long.MIN_VALUE; setDirty(); return true;
    }
    public void reorder(BlockPos pos,List<Integer> order) {
        var b=batches.get(pos.asLong()); if(b==null || order.size()!=b.queue.size()) return;
        var old=new ArrayList<>(b.queue); b.queue.clear(); for(int i:order) b.queue.add(old.get(i)); setDirty();
    }
    public boolean stir(BlockPos pos,long now) {
        var b=batches.get(pos.asLong());
        if(b==null || !b.rod || b.queue.isEmpty() || (now>=b.lastStir && now-b.lastStir<6)) return false;
        b.stirs=Math.min(64,b.stirs+1); b.lastStir=now; b.motion=b.motion.stir(now); setDirty(); return true;
    }
    public boolean beginProcess(BlockPos pos,long now) {
        var b=batches.get(pos.asLong()); if(b==null || b.queue.isEmpty() || b.lastProcess==now) return false;
        b.lastProcess=now; return true;
    }
    public void setHeatTicks(BlockPos pos,int ticks) {
        if(ticks<0 || ticks>12000) throw new IllegalArgumentException("Invalid heating progress");
        var b=batches.get(pos.asLong()); if(b!=null && b.heatTicks!=ticks) { b.heatTicks=ticks; setDirty(); }
    }
    public int mixedStirs(BlockPos pos,int index) {
        var b=batches.get(pos.asLong()); return b==null || index<0 || index>=b.queue.size() ? 0 : b.queue.get(index).mixedStirs();
    }
    public boolean refundable(BlockPos pos,int index) {
        var b=batches.get(pos.asLong()); return b!=null && index>=0 && index<b.queue.size() && b.queue.get(index).refundable();
    }
    public void finish(BlockPos pos,List<Integer> indices) {
        var b=batches.get(pos.asLong()); if(b==null) return;
        var descending=new ArrayList<>(indices); descending.sort(Comparator.reverseOrder());
        for(int index:descending) b.queue.remove(index);
        b.heatTicks=0; if(b.queue.isEmpty()) b.stirs=0; prune(pos,b); setDirty();
    }
    public void finish(BlockPos pos) {
        var b=batches.get(pos.asLong()); if(b==null || b.queue.isEmpty()) return;
        b.queue.remove(0); b.heatTicks=0; if(b.queue.isEmpty()) b.stirs=0;
        prune(pos,b); setDirty();
    }
    public void cancel(BlockPos pos) {
        var b=batches.get(pos.asLong()); if(b==null) return;
        b.queue.removeIf(p -> p.mixedStirs()==0); b.stirs=0; b.heatTicks=0; prune(pos,b); setDirty();
    }
    private void prune(BlockPos pos,Batch b) { if(!b.rod && b.queue.isEmpty()) batches.remove(pos.asLong()); }
    public void remove(BlockPos pos) { if(batches.remove(pos.asLong())!=null) setDirty(); }
    @Override public CompoundTag save(CompoundTag tag) {
        var rows=new ListTag();
        for(var entry:batches.entrySet()) {
            var b=entry.getValue(); var row=new CompoundTag(); row.putLong("p",entry.getKey()); row.putBoolean("rod",b.rod);
            var queue=new ListTag();
            for(var portion:b.queue) { var part=new CompoundTag(); part.put("item",portion.item().save(new CompoundTag())); part.putBoolean("refundable",portion.refundable()); part.putInt("mixedStirs",portion.mixedStirs()); queue.add(part); }
            row.put("queue",queue); row.putInt("stirs",b.stirs); row.putInt("heat",b.heatTicks); row.putLong("lastStir",b.lastStir); row.putLong("motionStart",b.motion.startTick()); row.putLong("motionStop",b.motion.stopTick()); row.putFloat("motionBase",b.motion.baseAngle()); rows.add(row);
        }
        tag.put("entries",rows); return tag;
    }
    public static CauldronMixingData load(CompoundTag tag) {
        var data=new CauldronMixingData(); var rows=tag.getList("entries",Tag.TAG_COMPOUND);
        for(int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i); var b=new Batch(); b.rod=row.getBoolean("rod");
            var queue=row.getList("queue",Tag.TAG_COMPOUND);
            for(int j=0;j<Math.min(8,queue.size());j++) { var part=queue.getCompound(j); addLoaded(b,part.getCompound("item"),part.getBoolean("refundable"),part.getInt("mixedStirs")); }
            // Migrate the previous single-ingredient save format.
            if(!row.contains("queue") && row.contains("ingredient",Tag.TAG_COMPOUND)) addLoaded(b,row.getCompound("ingredient"),row.getBoolean("refundable"),0);
            b.stirs=Math.max(0,Math.min(64,row.getInt("stirs"))); b.heatTicks=Math.max(0,Math.min(12000,row.getInt("heat"))); b.lastStir=row.getLong("lastStir");
            if(row.contains("motionStart")) {
                try { b.motion=new CauldronStirMotion(row.getLong("motionStart"),row.getLong("motionStop"),row.getFloat("motionBase")); }
                catch(IllegalArgumentException ignored) { b.motion=CauldronStirMotion.IDLE; }
            }
            if(b.rod || !b.queue.isEmpty()) data.batches.put(row.getLong("p"),b);
        }
        return data;
    }
    private static void addLoaded(Batch b,CompoundTag tag,boolean refundable,int mixedStirs) {
        var item=ItemStack.of(tag); if(item.isEmpty()) return; item.setCount(1); b.queue.add(new Portion(item,refundable,Math.max(0,Math.min(64,mixedStirs))));
    }
}
