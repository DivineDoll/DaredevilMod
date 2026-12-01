package com.divinedoll.clinic;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ClinicAddon.ID)
public class ClinicAddon {
    public static final String ID = "chromeware_clinic";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);

    public static final DeferredItem<ClinicKitItem> KIT =
        ITEMS.register("clinic_kit", () -> new ClinicKitItem(new Item.Properties().stacksTo(16)));

    public ClinicAddon(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(ClinicAddon::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(KIT.get());
        }
    }
}
