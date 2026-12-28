package warlockeryprobe;

import java.util.Collections;
import java.util.IdentityHashMap;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Optional test-only companion. Never packaged into a release JAR. */
@Mod(value = "warlockeryprobe", dist = Dist.CLIENT)
public final class ClientProbe {
    public ClientProbe(IEventBus events) {
        events.addListener(ClientProbe::check);
    }

    private static void check(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            verify(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE, 55);
            verify(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE, 7);
            verify(BuiltInClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU, 8);
            verifyEmptyHand();
            System.out.println("Warlockery client checks passed: 55 entities, 7 block entities, 8 screens, empty cauldron hand.");
        });
    }

    private static void verify(Registry<?> providers, Registry<?> types, int expected) {
        var values = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (var id : providers.keySet()) {
            if (!id.getNamespace().equals("warlockery")) continue;
            Object provider = providers.getValue(id);
            if (types.getValue(id) == null || provider == null || !values.add(provider)) {
                throw new AssertionError("Invalid or duplicate client entry " + id);
            }
        }
        if (values.size() != expected) throw new AssertionError(providers.key() + " count " + values.size());
    }

    private static void verifyEmptyHand() {
        var block = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("warlockery", "cauldron"));
        try {
            var use = block.getClass().getDeclaredMethod("useItemOn", ItemStack.class, BlockState.class, Level.class,
                BlockPos.class, Player.class, InteractionHand.class, BlockHitResult.class);
            use.setAccessible(true);
            // An empty stack must delegate immediately, before touching world state or fluid capabilities.
            Object result = use.invoke(block, ItemStack.EMPTY, block.defaultBlockState(), null,
                BlockPos.ZERO, null, InteractionHand.MAIN_HAND, null);
            if (result != InteractionResult.TRY_WITH_EMPTY_HAND) throw new AssertionError("Empty-hand result " + result);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not exercise the cauldron", e);
        }
    }
}
