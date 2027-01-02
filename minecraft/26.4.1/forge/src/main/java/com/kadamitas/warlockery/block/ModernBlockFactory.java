package com.kadamitas.warlockery.block;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.PushReaction;

public final class ModernBlockFactory {
    private static final Set<String> WOOD_SLABS = Set.of("rowan_slab", "alder_slab", "hawthorn_slab");
    private static final Set<String> WOOD_STAIRS = Set.of("stairswoodrowan", "stairswoodalder", "stairswoodhawthorn");
    private static final Map<String, Specification> SPECIFICATIONS = Map.ofEntries(
        entry("alderwooddoor", Shape.DOOR, Family.WOOD),
        entry("rowanwooddoor", Shape.DOOR, Family.WOOD),
        entry("icedoor", Shape.DOOR, Family.ICE),
        entry("icepressureplate", Shape.PRESSURE_PLATE, Family.ICE),
        entry("snowpressureplate", Shape.PRESSURE_PLATE, Family.SNOW),
        entry("icefence", Shape.FENCE, Family.ICE),
        entry("stockade", Shape.FENCE, Family.WOOD),
        entry("spruce_stockade", Shape.FENCE, Family.WOOD),
        entry("birch_stockade", Shape.FENCE, Family.WOOD),
        entry("jungle_stockade", Shape.FENCE, Family.WOOD),
        entry("rowan_stockade", Shape.FENCE, Family.WOOD),
        entry("alder_stockade", Shape.FENCE, Family.WOOD),
        entry("hawthorn_stockade", Shape.FENCE, Family.WOOD),
        entry("acacia_stockade", Shape.FENCE, Family.WOOD),
        entry("dark_oak_stockade", Shape.FENCE, Family.WOOD),
        entry("icestockade", Shape.FENCE, Family.ICE),
        entry("icefencegate", Shape.FENCE_GATE, Family.ICE),
        entry("iceslab", Shape.SLAB, Family.ICE),
        entry("icedoubleslab", Shape.SLAB, Family.ICE),
        entry("snowslab", Shape.SLAB, Family.SNOW),
        entry("snowdoubleslab", Shape.SLAB, Family.SNOW),
        entry("hexwoodslab", Shape.SLAB, Family.WOOD),
        entry("rowan_slab", Shape.SLAB, Family.WOOD),
        entry("alder_slab", Shape.SLAB, Family.WOOD),
        entry("hawthorn_slab", Shape.SLAB, Family.WOOD),
        entry("hexwooddoubleslab", Shape.SLAB, Family.WOOD),
        entry("icestairs", Shape.STAIRS, Family.ICE),
        entry("snowstairs", Shape.STAIRS, Family.SNOW),
        entry("stairswoodalder", Shape.STAIRS, Family.WOOD),
        entry("stairswoodhawthorn", Shape.STAIRS, Family.WOOD),
        entry("stairswoodrowan", Shape.STAIRS, Family.WOOD),
        entry("hex_ladder", Shape.LADDER, Family.WOOD)
    );

    private ModernBlockFactory() {
    }

    public static boolean supports(final String id) {
        return SPECIFICATIONS.containsKey(id);
    }

    public static Optional<Shape> shapeOf(final String id) {
        return Optional.ofNullable(SPECIFICATIONS.get(id)).map(Specification::shape);
    }

    public static Set<String> supportedIds() {
        return SPECIFICATIONS.keySet();
    }

    public static Class<? extends Block> implementationType(final String id) {
        final Specification specification = Optional.ofNullable(SPECIFICATIONS.get(id))
            .orElseThrow(() -> new IllegalArgumentException("Unsupported shaped block: " + id));
        if (WOOD_SLABS.contains(id)) {
            return WoodSlab.class;
        }
        if (WOOD_STAIRS.contains(id)) {
            return WoodStairs.class;
        }
        if ("alderwooddoor".equals(id)) {
            return SignalDoorBlock.class;
        }
        if ("rowanwooddoor".equals(id)) {
            return RunedDoorBlock.class;
        }
        if ("hex_ladder".equals(id)) {
            return WarlockLadderBlock.class;
        }
        if (id.endsWith("stockade")) {
            return StockadeBlock.class;
        }
        if ("icepressureplate".equals(id)) {
            return IcyPressurePlateBlock.class;
        }
        return switch (specification.shape()) {
            case BUTTON -> ButtonBlock.class;
            case DOOR -> DoorBlock.class;
            case FENCE -> FenceBlock.class;
            case FENCE_GATE -> FenceGateBlock.class;
            case LADDER -> LadderBlock.class;
            case PRESSURE_PLATE -> PressurePlateBlock.class;
            case SLAB -> id.endsWith("doubleslab") ? DoubleSlabBlock.class : SlabBlock.class;
            case STAIRS -> StairBlock.class;
        };
    }

    public static Block create(final String id, final BlockBehaviour.Properties properties) {
        final Specification specification = Optional.ofNullable(SPECIFICATIONS.get(id))
            .orElseThrow(() -> new IllegalArgumentException("Unsupported shaped block: " + id));
        if (specification.family() == Family.SNOW) {
            properties.strength(0.2F).sound(BlockSoundSets.SNOW);
        } else if (specification.family() == Family.WOOD && specification.shape() == Shape.SLAB) {
            properties.strength(2.0F, 5.0F).ignitedByLava();
        } else if (specification.family() == Family.WOOD && specification.shape() == Shape.STAIRS) {
            properties.strength(2.0F, 3.0F).ignitedByLava();
        }
        if (WOOD_SLABS.contains(id)) {
            return new WoodSlab(properties);
        }
        if (WOOD_STAIRS.contains(id)) {
            return new WoodStairs(specification.family().baseBlock().defaultBlockState(), properties,
                "stairswoodhawthorn".equals(id));
        }
        if ("alderwooddoor".equals(id)) {
            return new SignalDoorBlock(properties.noOcclusion().pushReaction(PushReaction.POPPED));
        }
        if ("rowanwooddoor".equals(id)) {
            return new RunedDoorBlock(properties.noOcclusion().pushReaction(PushReaction.POPPED));
        }
        return switch (specification.shape()) {
            case BUTTON -> new ButtonBlock(specification.blockSetType(), specification.family() == Family.WOOD ? 30 : 20,
                properties.noCollision().pushReaction(PushReaction.POPPED));
            case DOOR -> new DoorBlock(specification.blockSetType(),
                properties.noOcclusion().pushReaction(PushReaction.POPPED));
            case FENCE -> id.endsWith("stockade")
                ? new StockadeBlock(properties)
                : new FenceBlock(properties);
            case FENCE_GATE -> new FenceGateBlock(WoodType.OAK, properties);
            case LADDER -> new WarlockLadderBlock(
                properties.noOcclusion().sound(BlockSoundSets.LADDER).pushReaction(PushReaction.POPPED));
            case PRESSURE_PLATE -> "icepressureplate".equals(id)
                ? new IcyPressurePlateBlock(properties.noCollision().pushReaction(PushReaction.POPPED))
                : new PressurePlateBlock(specification.blockSetType(),
                    properties.noCollision().pushReaction(PushReaction.POPPED));
            case SLAB -> id.endsWith("doubleslab") ? new DoubleSlabBlock(properties) : new SlabBlock(properties);
            case STAIRS -> new StairBlock(specification.family().baseBlock().defaultBlockState(), properties);
        };
    }

    private static final class WoodSlab extends SlabBlock {
        private WoodSlab(final BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public int getFireSpreadSpeed(final BlockState state, final BlockGetter level, final BlockPos pos,
                                      final Direction face) {
            return state.getValue(WATERLOGGED) ? 0 : 5;
        }

        @Override
        public int getFlammability(final BlockState state, final BlockGetter level, final BlockPos pos,
                                   final Direction face) {
            return state.getValue(WATERLOGGED) ? 0 : 20;
        }
    }

    private static final class WoodStairs extends StairBlock {
        private final boolean hawthorn;

        private WoodStairs(final BlockState base, final BlockBehaviour.Properties properties, final boolean hawthorn) {
            super(base, properties);
            this.hawthorn = hawthorn;
        }

        @Override
        public int getFireSpreadSpeed(final BlockState state, final BlockGetter level, final BlockPos pos,
                                      final Direction face) {
            return state.getValue(WATERLOGGED) ? 0 : (hawthorn ? 1 : 5);
        }

        @Override
        public int getFlammability(final BlockState state, final BlockGetter level, final BlockPos pos,
                                   final Direction face) {
            return state.getValue(WATERLOGGED) ? 0 : (hawthorn ? 1 : 20);
        }
    }

    private static Map.Entry<String, Specification> entry(
        final String id,
        final Shape shape,
        final Family family
    ) {
        return Map.entry(id, new Specification(shape, family));
    }

    public enum Shape {
        BUTTON,
        DOOR,
        FENCE,
        FENCE_GATE,
        LADDER,
        PRESSURE_PLATE,
        SLAB,
        STAIRS
    }

    private enum Family {
        WOOD,
        STONE,
        ICE,
        SNOW;

        private BlockSetType blockSetType() {
            return this == WOOD || this == SNOW ? BlockSetType.DEFAULT_WOOD : BlockSetType.STONE;
        }

        private Block baseBlock() {
            return switch (this) {
                case WOOD -> Blocks.OAK_PLANKS;
                case STONE -> Blocks.STONE;
                case ICE -> Blocks.PACKED_ICE;
                case SNOW -> Blocks.SNOW_BLOCK;
            };
        }
    }

    private record Specification(Shape shape, Family family) {
        private BlockSetType blockSetType() {
            return family.blockSetType();
        }
    }
}
