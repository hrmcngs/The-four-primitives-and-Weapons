/*
 *    MCreator note:
 *
 *    If you lock base mod element files, you can edit this file and it won't get overwritten.
 *    If you change your modid or package, you need to apply these changes to this file MANUALLY.
 *
 *    Settings in @Mod annotation WON'T be changed in case of the base mod element
 *    files lock too, so you need to set them manually here in such case.
 *
 *    If you do not lock base mod element files in Workspace settings, this file
 *    will be REGENERATED on each build.
 *
 */
package the_four_primitives_and_weapons;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.common.MinecraftForge;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.FriendlyByteBuf;

import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModVillagerProfessions;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModTabs;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModMobEffects;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModMenus;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModFeatures;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModEntities;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModEnchantments;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModCustomEntities;
import the_four_primitives_and_weapons.init.CustomEntityInit;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModBlocks;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModBlockEntities;

import java.util.function.Supplier;
import java.util.function.Function;
import java.util.function.BiConsumer;

@Mod("the_four_primitives_and_weapons")
public class TheFourPrimitivesAndWeaponsMod {
	public static final Logger LOGGER = LogManager.getLogger(TheFourPrimitivesAndWeaponsMod.class);
	public static final String MODID = "the_four_primitives_and_weapons";

	public TheFourPrimitivesAndWeaponsMod() {
		MinecraftForge.EVENT_BUS.register(this);
		IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
		bus.addListener(the_four_primitives_and_weapons.integration.casting.ExternalMetalPack::onAddPackFinders);

		// クライアント側: ItemDisplayContext (SAYA_BACK / SAYA_BELT) を最早期に登録。
		// JSON モデルロード (ItemTransforms.Deserializer) より前に登録されていないと、
		// "the_four_primitives_and_weapons:back" / ":belt" キーが unknown 扱いになり、
		// saya の back/belt 用 display 値が無視されて透明化または通常 transform に
		// なってしまう。FMLClientSetupEvent からの呼び出しと併用。
		if (net.minecraftforge.fml.loading.FMLEnvironment.dist
				== net.minecraftforge.api.distmarker.Dist.CLIENT) {
			the_four_primitives_and_weapons.client.MawDisplayContexts.init();
			bus.addListener(the_four_primitives_and_weapons.client.MisakiFontPack::onAddPackFinders);
		}

		TheFourPrimitivesAndWeaponsModTabs.REGISTRY.register(bus);
		TheFourPrimitivesAndWeaponsModBlocks.REGISTRY.register(bus);
		TheFourPrimitivesAndWeaponsModItems.REGISTRY.register(bus);
        the_four_primitives_and_weapons.init.TicexCastingRegistrar.register(bus);
		the_four_primitives_and_weapons.init.BladeDimensionItems.register(bus);
		the_four_primitives_and_weapons.init.BladeCrystalInit.register(bus);
		TheFourPrimitivesAndWeaponsModEntities.REGISTRY.register(bus);
		TheFourPrimitivesAndWeaponsModCustomEntities.REGISTRY.register(bus);
		CustomEntityInit.CUSTOM_ENTITIES.register(bus);
		CustomEntityInit.CUSTOM_ITEMS.register(bus);
		the_four_primitives_and_weapons.init.ButterflyInit.ENTITIES.register(bus);
		the_four_primitives_and_weapons.init.ButterflyInit.ITEMS.register(bus);
		the_four_primitives_and_weapons.init.KnifeExtrasRegistrar.ITEMS.register(bus);
		the_four_primitives_and_weapons.init.MeijiUniformRegistrar.ITEMS.register(bus);
		TheFourPrimitivesAndWeaponsModBlockEntities.REGISTRY.register(bus);
		TheFourPrimitivesAndWeaponsModFeatures.REGISTRY.register(bus);

		TheFourPrimitivesAndWeaponsModMobEffects.REGISTRY.register(bus);

		TheFourPrimitivesAndWeaponsModEnchantments.REGISTRY.register(bus);
		the_four_primitives_and_weapons.init.CustomEnchantmentInit.REGISTRY.register(bus);
		the_four_primitives_and_weapons.init.CustomMobEffectInit.REGISTRY.register(bus);

		TheFourPrimitivesAndWeaponsModMenus.REGISTRY.register(bus);

		TheFourPrimitivesAndWeaponsModVillagerProfessions.PROFESSIONS.register(bus);

		// Magical Katana 解放クラフトレシピのシリアライザ
		the_four_primitives_and_weapons.item.MagicalKatanaUnlockRecipe.Registrar.SERIALIZERS.register(bus);
		// 鞘の染色クラフトレシピのシリアライザ
		the_four_primitives_and_weapons.item.SayaDyeRecipe.Registrar.SERIALIZERS.register(bus);
        the_four_primitives_and_weapons.item.NinjatoCordRecipe.Registrar.SERIALIZERS.register(bus);
		// 鞘のスタイル ( 塗/木目/着せ/刻 ) クラフトレシピのシリアライザ
		the_four_primitives_and_weapons.item.SayaStyleRecipe.Registrar.SERIALIZERS.register(bus);
		// 鞘クラフト ( 使った木を木目鞘に ) のシリアライザ
		the_four_primitives_and_weapons.item.SayaWoodCraftRecipe.Registrar.SERIALIZERS.register(bus);
		// 漆の木 ( ブロック一式 )
		the_four_primitives_and_weapons.init.UrushiWoodInit.register(bus);
		the_four_primitives_and_weapons.init.FloweringWoodInit.register(bus);
		the_four_primitives_and_weapons.init.OsmanthusFoodInit.register(bus);
		// 刀の拵え ( 柄/鍔 の染色 ) レシピのシリアライザ
		the_four_primitives_and_weapons.item.KatanaFittingRecipe.Registrar.SERIALIZERS.register(bus);
		the_four_primitives_and_weapons.item.TicexWeaponRecipe.Registrar.SERIALIZERS.register(bus);
		// 拵え台 ( ブロック + アイテム + メニュー )
		the_four_primitives_and_weapons.init.KoshiraeInit.register(bus);
		// ( 機織り模様機能は廃止: 個性は 仕立て [ 木目/着せ/刻/漆各種/石目/鮫 ] + 染色 で出す )
	}

	private static final String PROTOCOL_VERSION = "10";
	public static final SimpleChannel PACKET_HANDLER = NetworkRegistry.newSimpleChannel(new ResourceLocation(MODID, MODID), () -> PROTOCOL_VERSION, PROTOCOL_VERSION::equals, PROTOCOL_VERSION::equals);
	private static int messageID = 0;

	public static <T> void addNetworkMessage(Class<T> messageType, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder, BiConsumer<T, Supplier<NetworkEvent.Context>> messageConsumer) {
		PACKET_HANDLER.registerMessage(messageID, messageType, encoder, decoder, messageConsumer);
		messageID++;
	}

	private static final the_four_primitives_and_weapons.performance.TickWorkQueue workQueue = new the_four_primitives_and_weapons.performance.TickWorkQueue();

	public static void queueServerWork(int tick, Runnable action) {
        action = the_four_primitives_and_weapons.skill.AttackHandContext.carry(action);
        // 遅延発動する武器スキルも、通常攻撃と区別できるよう実行文脈を引き継ぐ。
        if (the_four_primitives_and_weapons.util.NinjatoTetherCutRule.inSkill()) {
            Runnable skillAction = action;
            action = () -> {
                the_four_primitives_and_weapons.util.NinjatoTetherCutRule.beginSkill();
                try { skillAction.run(); }
                finally { the_four_primitives_and_weapons.util.NinjatoTetherCutRule.endSkill(); }
            };
        }
		workQueue.add(tick, action);
	}

	@SubscribeEvent
	public void tick(TickEvent.ServerTickEvent event) {
		if (event.phase == TickEvent.Phase.END) {
			workQueue.tick();
		}
	}
    @SubscribeEvent
    public void clearScheduledWork(net.minecraftforge.event.server.ServerStoppedEvent event) {
        workQueue.clear();
    }

}
