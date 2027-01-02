package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.block.AltarChaliceBlock;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class AltarUpgradeResolver {
    private AltarUpgradeResolver() {
    }

    public static Stream<UpgradeClass> classes(final BlockState state) {
        if (state.getBlock() instanceof AltarChaliceBlock && state.getValue(AltarChaliceBlock.FILLED)) {
            return Stream.of(UpgradeClass.FILLED_CHALICE);
        }
        return Stream.of(UpgradeClass.values()).filter(upgrade -> upgrade.matches(state));
    }

    public static Stream<UpgradeClass> classes(final ItemStack stack) {
        if (stack.isEmpty()) return Stream.empty();
        return Stream.of(UpgradeClass.values()).filter(upgrade -> upgrade.matches(stack));
    }

    public static Modifiers resolve(final Stream<UpgradeClass> upgrades) {
        // Walk from the core outwards. The first artifact of each family occupies its slot.
        final var families = EnumSet.noneOf(UpgradeFamily.class);
        final var active = EnumSet.noneOf(UpgradeClass.class);
        upgrades.forEachOrdered(upgrade -> {
            if (families.add(upgrade.family())) active.add(upgrade);
        });
        final int egg = active.contains(UpgradeClass.PARADOX_EGG) ? 10 : 1;
        final int pentacle = active.contains(UpgradeClass.PENTACLE) ? 2 : 1;
        final int capacity = 1 + active.stream().mapToInt(upgrade -> upgrade.capacityBonus).sum();
        final int recharge = 1 + active.stream().mapToInt(upgrade -> upgrade.rechargeBonus).sum();
        return new Modifiers(capacity * egg, recharge * pentacle * egg, active);
    }

    public enum UpgradeClass {
        TORCH(UpgradeFamily.LIGHT, 0, 1),
        CANDELABRA(UpgradeFamily.LIGHT, 0, 2),
        SKULL(UpgradeFamily.SKULL, 1, 1),
        WITHER_SKULL(UpgradeFamily.SKULL, 2, 2),
        PLAYER_HEAD(UpgradeFamily.SKULL, 3, 3),
        FILLED_CHALICE(UpgradeFamily.CHALICE, 2, 0),
        CHALICE(UpgradeFamily.CHALICE, 1, 0),
        PENTACLE(UpgradeFamily.PENTACLE, 0, 0),
        PARADOX_EGG(UpgradeFamily.PARADOX_EGG, 0, 0),
        BRANCH(UpgradeFamily.BRANCH, 0, 0);

        private final UpgradeFamily family;
        private final int capacityBonus;
        private final int rechargeBonus;

        UpgradeClass(final UpgradeFamily family, final int capacityBonus, final int rechargeBonus) {
            this.family = family;
            this.capacityBonus = capacityBonus;
            this.rechargeBonus = rechargeBonus;
        }

        public UpgradeFamily family() {
            return family;
        }

        private boolean matches(final BlockState state) {
            return switch (this) {
                case BRANCH -> false;
                case TORCH -> state.is(WarlockeryTags.Blocks.ALTAR_TORCH_UPGRADES);
                case CANDELABRA -> state.is(WarlockeryTags.Blocks.ALTAR_CANDELABRA_UPGRADES);
                case SKULL -> state.is(WarlockeryTags.Blocks.ALTAR_SKULL_UPGRADES);
                case WITHER_SKULL -> state.is(WarlockeryTags.Blocks.ALTAR_WITHER_SKULL_UPGRADES);
                case PLAYER_HEAD -> state.is(WarlockeryTags.Blocks.ALTAR_PLAYER_HEAD_UPGRADES);
                case CHALICE -> state.is(WarlockeryTags.Blocks.ALTAR_CHALICE_UPGRADES);
                case FILLED_CHALICE -> state.is(WarlockeryTags.Blocks.ALTAR_FILLED_CHALICE_UPGRADES);
                case PENTACLE -> state.is(WarlockeryTags.Blocks.ALTAR_PENTACLE_UPGRADES);
                case PARADOX_EGG -> state.is(WarlockeryTags.Blocks.ALTAR_PARADOX_EGG_UPGRADES);
            };
        }

        private boolean matches(final ItemStack stack) {
            return switch (this) {
                case BRANCH -> stack.is(ModItems.ALL.get("mysticbranch").get());
                case TORCH -> stack.is(WarlockeryTags.Items.ALTAR_TORCH_UPGRADES);
                case CANDELABRA -> stack.is(WarlockeryTags.Items.ALTAR_CANDELABRA_UPGRADES);
                case SKULL -> stack.is(WarlockeryTags.Items.ALTAR_SKULL_UPGRADES);
                case WITHER_SKULL -> stack.is(WarlockeryTags.Items.ALTAR_WITHER_SKULL_UPGRADES);
                case PLAYER_HEAD -> stack.is(WarlockeryTags.Items.ALTAR_PLAYER_HEAD_UPGRADES);
                case CHALICE -> stack.is(WarlockeryTags.Items.ALTAR_CHALICE_UPGRADES);
                case FILLED_CHALICE -> stack.is(WarlockeryTags.Items.ALTAR_FILLED_CHALICE_UPGRADES);
                case PENTACLE -> stack.is(WarlockeryTags.Items.ALTAR_PENTACLE_UPGRADES);
                case PARADOX_EGG -> stack.is(WarlockeryTags.Items.ALTAR_PARADOX_EGG_UPGRADES);
            };
        }
    }

    public enum UpgradeFamily {
        LIGHT,
        SKULL,
        CHALICE,
        PENTACLE,
        PARADOX_EGG,
        BRANCH
    }

    public record Modifiers(
        double capacityMultiplier,
        int rechargeMultiplier,
        Set<UpgradeClass> activeClasses
    ) {
        public Modifiers {
            activeClasses = Set.copyOf(activeClasses);
        }

        public int applyCapacity(final int baseCapacity) {
            return (int) Math.floor(baseCapacity * capacityMultiplier);
        }

        public int applyRecharge(final int baseRecharge) {
            return baseRecharge * rechargeMultiplier;
        }
    }
}
