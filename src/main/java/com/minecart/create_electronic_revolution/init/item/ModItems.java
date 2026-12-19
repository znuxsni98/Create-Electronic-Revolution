package com.minecart.create_electronic_revolution.init.item;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import com.minecart.create_electronic_revolution.content.item.AmethystTransistorItem;
import com.minecart.create_electronic_revolution.content.item.OldHardDriveItem;
import com.minecart.create_electronic_revolution.content.item.ProgramDiskItem;
import com.minecart.create_electronic_revolution.content.item.StorageDriveItem;
import com.minecart.create_electronic_revolution.content.wireless.NetworkConnectorItem;
import com.minecart.create_electronic_revolution.init.block.ModBlocks;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 物品注册中心。
 */
public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, CreateElectronicRevolution.MOD_ID);

    public static final RegistryObject<Item> AMETHYST_TRANSISTOR = ITEMS.register(
            "amethyst_transistor",
            () -> new AmethystTransistorItem(new Item.Properties()));

    public static final RegistryObject<Item> PROGRAM_DISK = ITEMS.register(
            "program_disk",
            () -> new ProgramDiskItem(new Item.Properties()));

    public static final RegistryObject<Item> OLD_HARD_DRIVE = ITEMS.register(
            "old_hard_drive",
            () -> new OldHardDriveItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> STORAGE_DRIVE = ITEMS.register(
            "storage_drive",
            () -> new StorageDriveItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> NETWORK_CONNECTOR = ITEMS.register(
            "network_connector",
            () -> new NetworkConnectorItem(ModBlocks.NETWORK_CONNECTOR.get(), new Item.Properties().stacksTo(16)));

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
