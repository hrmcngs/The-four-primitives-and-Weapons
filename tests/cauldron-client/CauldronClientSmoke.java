import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import the_four_primitives_and_weapons.brewing.*;
import the_four_primitives_and_weapons.client.CauldronIngredientRenderer;
import the_four_primitives_and_weapons.init.*;
import the_four_primitives_and_weapons.world.*;

/** Drives actual client key input, ray picking, block-use packets and an isolated integrated server. */
public final class CauldronClientSmoke {
    private record Step(String name,Runnable action,BooleanSupplier complete,int timeout) {}
    private final java.util.function.Consumer<TickEvent.ClientTickEvent> listener=this::tick;
    private final Minecraft mc;
    private final Path output;
    private final BlockPos pos=new BlockPos(0,65,0);
    private final List<Step> steps=new ArrayList<>();
    private int tick,index,enteredAt,nextTick,stopAt=-1;
    private boolean started,worldRequested,prepared;
    private CauldronClientSmoke(Minecraft mc,String output) { this.mc=mc; this.output=Path.of(output); }
    public static void install(Minecraft mc,String output) {
        var test=new CauldronClientSmoke(mc,output);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL,false,TickEvent.ClientTickEvent.class,test.listener);
    }
    private void trace(String message) {
        try { Files.writeString(output.resolveSibling("client-trace.log"),message+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND); }
        catch(Exception e) { throw new RuntimeException(e); }
    }
    private <T> T server(Function<ServerPlayer,T> action) {
        try {
            var integrated=mc.getSingleplayerServer();
            if(integrated==null || mc.player==null) throw new IllegalStateException("No test world");
            var id=mc.player.getUUID();
            return integrated.submit(() -> action.apply(Objects.requireNonNull(integrated.getPlayerList().getPlayer(id)))).get(8,TimeUnit.SECONDS);
        } catch(Exception e) { throw new RuntimeException(e); }
    }
    private void aim(Vec3 point) {
        var delta=point.subtract(mc.player.getEyePosition(1));
        float yaw=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90);
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.x*delta.x+delta.z*delta.z)));
        mc.player.setYRot(yaw); mc.player.yRotO=yaw; mc.player.setXRot(pitch); mc.player.xRotO=pitch;
        mc.gameRenderer.pick(1);
    }
    private void use(int slot,Vec3 point) {
        mc.player.getInventory().selected=slot; aim(point);
        KeyMapping.click(mc.options.keyUse.getKey());
    }
    private void screenshot(String name) {
        try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(output.resolveSibling(name)); trace("SCREENSHOT "+name);
        } catch(Exception e) { throw new RuntimeException(e); }
    }
    private void fixture() {
        server(player -> {
            var world=player.serverLevel();
            for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++) {
                world.setBlockAndUpdate(new BlockPos(x,64,z),Blocks.STONE.defaultBlockState());
                for(int y=65;y<=69;y++) world.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            }
            world.setBlockAndUpdate(pos,Blocks.CAULDRON.defaultBlockState());
            world.setDayTime(1000); world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,world.getServer());
            world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,world.getServer());
            player.getInventory().clearContent();
            player.getInventory().setItem(0,new ItemStack(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()));
            player.getInventory().setItem(1,new ItemStack(Items.NETHER_WART,16));
            player.getInventory().setItem(2,new ItemStack(Items.GOLDEN_CARROT,16));
            player.getInventory().setItem(3,new ItemStack(Items.GLASS_BOTTLE,4));
            player.getInventory().setItem(5,new ItemStack(Items.STONE,16));
            player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.WATER_BUCKET));
            player.getInventory().setItem(6,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
            player.getAbilities().mayfly=true; player.getAbilities().flying=true; player.onUpdateAbilities();
            player.connection.teleport(.5,66,2.3,180,30); player.inventoryMenu.broadcastChanges();
            return true;
        });
    }
    private void step(String name,Runnable action,BooleanSupplier done) { steps.add(new Step(name,action,done,180)); }
    private Vec3 body() { return new Vec3(.5,65.35,.5); }
    private Vec3 rod() {
        var motion=server(player -> CauldronMixingData.get(player.serverLevel()).motion(pos));
        return CauldronIngredientLayout.rodPoint(pos,motion.angle(mc.level.getGameTime(),0),1.25);
    }
    private void prepareSteps() {
        step("install rod through actual block-use packet",() -> use(0,body()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).rod(pos)));
        step("pour one water bottle through vanilla interaction",() -> use(6,body()),() -> server(p -> p.serverLevel().getBlockState(pos).is(Blocks.WATER_CAULDRON)));
        step("insert nether wart",() -> use(1,body()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).ingredients(pos).size()==1));
        step("insert golden carrot",() -> use(2,body()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).ingredients(pos).size()==2));
        step("offhand bucket cannot also fill or overwrite the brew",() -> {},() -> server(p -> p.getOffhandItem().is(Items.WATER_BUCKET)
                && p.serverLevel().getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL)==1));
        step("capture actual material rendering",() -> { mc.player.getInventory().selected=8; aim(body()); screenshot("01-materials.png"); },() -> true);
        step("cursor pickup without removing installed rod",() -> {
            var items=server(p -> CauldronMixingData.get(p.serverLevel()).displayIngredients(pos));
            int carrot=-1; for(int i=0;i<items.size();i++) if(items.get(i).is(Items.GOLDEN_CARROT)) carrot=i;
            if(carrot<0) throw new AssertionError("Missing carrot visual");
            var target=CauldronIngredientLayout.position(pos,items,carrot,9/16.0,0).add(-.05,0,0);
            use(8,target);
        },() -> server(p -> CauldronMixingData.get(p.serverLevel()).ingredients(pos).size()==1 && CauldronMixingData.get(p.serverLevel()).rod(pos)));
        step("reinsert recovered recipe material",() -> use(2,body()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).ingredients(pos).size()==2));
        for(int count=1;count<=3;count++) {
            final int expected=count;
            step("stir by aiming at visible rod, while holding stone "+count,() -> {
                mc.player.getInventory().selected=5; aim(rod());
                if(CauldronIngredientRenderer.rodTarget()==null) throw new AssertionError("Visible rod not selectable; vanilla hit="+mc.hitResult);
                KeyMapping.click(mc.options.keyUse.getKey());
            },() -> server(p -> CauldronMixingData.get(p.serverLevel()).stirs(pos)>=expected));
        }
        step("mixed materials vanish without consuming held block",() -> screenshot("02-mixed.png"),() -> server(p -> {
            var mix=CauldronMixingData.get(p.serverLevel());
            return mix.displayIngredients(pos).stream().allMatch(ItemStack::isEmpty) && p.getInventory().getItem(5).getCount()==16
                    && p.serverLevel().getBlockState(pos.above()).isAir();
        }));
        step("heat the mixed batch with a white burner",() -> server(p -> {
            var world=p.serverLevel(); world.setBlockAndUpdate(pos.below(),TheFourPrimitivesAndWeaponsModBlocks.ALCHEMICAL_BURNER.get().defaultBlockState());
            var burner=(AlchemicalBurnerBlockEntity)world.getBlockEntity(pos.below());
            burner.fuel(new ItemStack(Items.BLAZE_POWDER),true); burner.ignite(); return true;
        }),() -> server(p -> PotionUtils.getPotion(CauldronPotionData.get(p.serverLevel()).getPotion(pos))==Potions.NIGHT_VISION
                && !CauldronMixingData.get(p.serverLevel()).pending(pos)));
        step("capture final potion and burner rendering",() -> { aim(body()); screenshot("03-night-vision.png"); },() -> true);
        step("bottle final night vision through actual client use",() -> use(3,body()),() -> server(p -> p.getInventory().items.stream().anyMatch(stack -> stack.is(Items.POTION) && PotionUtils.getPotion(stack)==Potions.NIGHT_VISION)));
        step("remove visible rod with sneak-right-click",() -> { mc.options.keyShift.setDown(true); },() -> server(ServerPlayer::isShiftKeyDown));
        step("sneak rod click reaches server",() -> use(5,rod()),() -> server(p -> !CauldronMixingData.get(p.serverLevel()).rod(pos)
                && p.getInventory().contains(new ItemStack(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()))));        step("prepare creative-mode regression",() -> {
            mc.options.keyShift.setDown(false);
            server(p -> {
                p.setGameMode(GameType.CREATIVE); p.getAbilities().flying=true; p.onUpdateAbilities();
                p.getInventory().setItem(7,new ItemStack(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()));
                var world=p.serverLevel(); world.setBlockAndUpdate(pos,Blocks.WATER_CAULDRON.defaultBlockState());
                CauldronPotionData.get(world).remove(pos); CauldronMixingData.get(world).remove(pos); CauldronColorData.get(world).removeColor(pos);
                the_four_primitives_and_weapons.event.CauldronPotionHandler.syncRemove(world,pos);
                p.inventoryMenu.broadcastChanges(); return true;
            });
        },() -> mc.gameMode.getPlayerMode()==GameType.CREATIVE && server(p -> !p.isShiftKeyDown()));
        step("creative installation keeps the held stirrer",() -> use(7,body()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).rod(pos)
                && p.getInventory().getItem(7).is(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get())));
        step("creative ingredient input",() -> use(1,body()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).pending(pos)));
        step("held stirrer can operate an already installed rod",() -> use(7,rod()),() -> server(p -> CauldronMixingData.get(p.serverLevel()).stirs(pos)>=1
                && p.getInventory().getItem(7).getCount()==1));
        step("capture creative interaction",() -> screenshot("04-creative-stirring.png"),() -> true);

    }
    private void finish(Throwable error) {
        if(stopAt>=0) return;
        try {
            if(error==null) Files.writeString(output,"PASS real client input, rod selection, recovery, mixing, heating, bottling and rod removal\nPASS\n");
            else {
                var trace=new java.io.StringWriter(); error.printStackTrace(new java.io.PrintWriter(trace));
                Files.writeString(output,"FAIL at "+(index<steps.size()?steps.get(index).name():"startup")+"\n"+trace);
                if(mc.level!=null) screenshot("failure.png");
            }
        } catch(Exception e) { e.printStackTrace(); }
        mc.options.keyShift.setDown(false); stopAt=tick+30;
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END) return;
        tick++;
        if(stopAt>=0) { if(tick>=stopAt) { MinecraftForge.EVENT_BUS.unregister(listener); mc.stop(); } return; }
        try {
            if(tick>6000) throw new AssertionError("Client automation timed out");
            if(!worldRequested) {
                worldRequested=true; trace("CREATE disposable test world");
                mc.createWorldOpenFlows().createFreshLevel("cauldron_auto",new LevelSettings("Cauldron automation",GameType.SURVIVAL,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                        new WorldOptions(0,false,false),registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
                return;
            }
            if(mc.level==null || mc.player==null || mc.getSingleplayerServer()==null || mc.screen!=null) return;
            if(!prepared) { prepared=true; fixture(); prepareSteps(); nextTick=tick+30; return; }
            if(tick<nextTick) return;
            if(index>=steps.size()) { finish(null); return; }
            var step=steps.get(index);
            if(!started) { started=true; enteredAt=tick; trace("START "+step.name()); step.action().run(); }
            if(step.complete().getAsBoolean()) { trace("PASS "+step.name()); index++; started=false; nextTick=tick+8; }
            else if(tick-enteredAt>step.timeout()) throw new AssertionError("Timed out: "+step.name());
        } catch(Throwable error) { finish(error); }
    }
}
