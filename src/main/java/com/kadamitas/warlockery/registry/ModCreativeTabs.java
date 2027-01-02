package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.item.ArchfiendsUrnItem;
import com.kadamitas.warlockery.item.ArchfiendsUrnState;
import com.kadamitas.warlockery.Warlockery;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> REGISTRY =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Warlockery.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = REGISTRY.register("main", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup.warlockery.main"))
        .withTabsBefore(CreativeModeTabs.INGREDIENTS)
        .icon(() -> ModItems.ALL.get("ritual_knife").get().getDefaultInstance())
        .displayItems((_, output) -> CreativeInventoryCatalog.sortedIds(ModItems.ALL.keySet()).stream()
            .filter(BrewFactory::visibleInCreativeTab)
            .map(ModItems.ALL::get)
            .forEach(item -> {
                if (item.get() instanceof ArchfiendsUrnItem) {
                    for (int sockets = 1; sockets <= ArchfiendsUrnState.CAPACITY; sockets++) {
                        output.accept(ArchfiendsUrnState.empty(sockets));
                    }
                } else {
                    output.accept(item.get());
                }
            }))
        .build());

    private ModCreativeTabs() {
    }
}
