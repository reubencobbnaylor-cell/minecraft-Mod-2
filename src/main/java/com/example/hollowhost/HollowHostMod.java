package com.example.hollowhost;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(HollowHostMod.MODID)
public class HollowHostMod {
    public static final String MODID = "hollowhost";
    public static final String TAG_HUNTED = "hollowhost_hunted";
    public static final String TAG_LAST_NIGHT = "hollowhost_last_night";

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, MODID);

    public static final RegistryObject<EntityType<HollowManEntity>> HOLLOW_MAN = ENTITIES.register("hollow_man",
            () -> EntityType.Builder.of(HollowManEntity::new, MobCategory.MONSTER)
                    .sized(0.7f, 2.4f).clientTrackingRange(10).fireImmune().build(MODID + ":hollow_man"));
    public static final RegistryObject<Item> DOLL = ITEMS.register("doll", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> EGG = ITEMS.register("hollow_man_spawn_egg",
            () -> new ForgeSpawnEggItem(HOLLOW_MAN, 0xD9CFB4, 0x5A0A0A, new Item.Properties()));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> HOUSE = FEATURES.register("house",
            () -> new HouseFeature(NoneFeatureConfiguration.CODEC));

    public HollowHostMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        ITEMS.register(bus);
        FEATURES.register(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::tabs);
        MinecraftForge.EVENT_BUS.register(new GameEvents());
    }

    private void attributes(EntityAttributeCreationEvent e) {
        e.put(HOLLOW_MAN.get(), HollowManEntity.createAttributes().build());
    }

    private void tabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) e.accept(EGG);
    }
}
