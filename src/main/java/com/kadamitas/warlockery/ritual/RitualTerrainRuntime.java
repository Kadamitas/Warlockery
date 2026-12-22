package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewTreeGrowth;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.jspecify.annotations.Nullable;

final class RitualTerrainRuntime {
    static final int REQUIRED_VOLCANIC_SOURCES = 2;

    private RitualTerrainRuntime() {}

    static boolean repeat(final ServerLevel level, final BlockPos center, final int interval, final IntPredicate step) {
        if (!level.isLoaded(center)) return false;
        if (step.test(1)) {
            RitualPulses.schedule(level, interval, new BooleanSupplier() {
                private int stage = 1;

                @Override
                public boolean getAsBoolean() {
                    return level.isLoaded(center) && step.test(++stage);
                }
            });
        }
        return true;
    }

    @FunctionalInterface
    interface Arc {
        void visit(int x, int z, int error);
    }

    // Share the midpoint walk, including its running error for nested ice slices.
    static void arc(int x, int error, final Arc visitor) {
        int z = 0;
        while (x >= z) {
            visitor.visit(x, z, error);
            z++;
            if (error < 0) {
                error += 2 * z + 1;
            } else {
                x--;
                error += 2 * (z - x + 1);
            }
        }
    }

    static boolean fertility(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final RitualDefinition definition) {
        final int limit = definition.radius() + 2 * Math.min(6, RitualManager.helpers(level, center, caster));
        final Vec3 origin = Vec3.atCenterOf(center);
        level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
        return repeat(level, center, 5, stage -> {
            final int radius = stage + 3;
            final boolean enhanced = caster != null
                && EntityPresence.hasActiveFamiliar(caster, ModEntities.ALL.get("familiar_cat").get());
            final AABB area = new AABB(center).inflate(radius);
            for (Player player : level.getEntitiesOfClass(Player.class, area)) {
                if (!reached(player.distanceToSqr(origin), radius)) continue;
                player.removeEffect(MobEffects.POISON);
                player.removeEffect(MobEffects.NAUSEA);
                player.removeEffect(MobEffects.BLINDNESS);
                if (enhanced) {
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 1));
                    player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 2400));
                }
            }
            for (ZombieVillager zombie : level.getEntitiesOfClass(ZombieVillager.class, area)) {
                if (reached(zombie.distanceToSqr(origin), radius)) cureZombieVillager(level, zombie);
            }
            // Duplicates at the cardinal points are deliberate. They receive a second dose.
            arc(radius, 1 - radius, (x, z, _) -> {
                for (int dx : new int[] {x, -x}) {
                    for (int dz : new int[] {z, -z}) {
                        nourish(level, center.offset(dx, 0, dz), caster);
                        nourish(level, center.offset(dz, 0, dx), caster);
                    }
                }
            });
            return radius < limit;
        });
    }

    private static boolean reached(final double distanceSquared, final int radius) {
        return distanceSquared > (radius - 1) * (radius - 1) && distanceSquared <= radius * radius;
    }

    private static void nourish(final ServerLevel level, final BlockPos column, final @Nullable Player caster) {
        final BlockPos pos = surface(level, column, 15, false);
        if (pos == null) return;
        level.sendParticles(SpellParticleOption.create(ParticleTypes.EFFECT, 0xFFFFFFFF, 1.0F),
            pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 16, 0.4, 0.5, 0.4, 0.02);
        if (caster != null) fertilize(level, pos, caster);
    }

    private static void fertilize(final ServerLevel level, final BlockPos pos, final @Nullable Player caster) {
        final BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SaplingBlock && BrewTreeGrowth.fertilizeRitualSapling(level, pos, caster)) return;
        if (state.getBlock() instanceof BonemealableBlock growable
            && growable.isValidBonemealTarget(level, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION)
            && growable.isBonemealSuccess(level, level.getRandom(), pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION)
            && MagicBlockProtection.mayReplace(level, pos, caster)) {
            growable.performBonemeal(level, level.getRandom(), pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
        }
    }

    private static void cureZombieVillager(final ServerLevel level, final ZombieVillager zombie) {
        if (!ForgeEventFactory.canLivingConvert(zombie, EntityTypes.VILLAGER, _ -> { })) {
            return;
        }
        zombie.convertTo(EntityTypes.VILLAGER, ConversionParams.single(zombie, false, false), villager -> {
            villager.setVillagerDataFinalized(zombie.getVillagerDataFinalized());
            villager.setVillagerData(zombie.getVillagerData());
            villager.setVillagerXp(zombie.getVillagerXp());
            villager.finalizeSpawn(
                level,
                level.getCurrentDifficultyAt(villager.blockPosition()),
                EntitySpawnReason.CONVERSION,
                null
            );
            villager.refreshBrain(level);
            villager.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200));
            level.levelEvent(null, 1027, zombie.blockPosition(), 0);
            ForgeEventFactory.onLivingConvert(zombie, villager);
        });
    }

    private static Stream<BlockPos> vegetationArea(final BlockPos center, final int radius) {
        return BlockPos.betweenClosedStream(center.offset(-radius, -2, -radius), center.offset(radius, 3, radius));
    }

    static boolean forestation(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final RitualDefinition definition) {
        final Identifier id = Identifier.tryParse(definition.target());
        if (id == null || !(BuiltInRegistries.BLOCK.getValue(id) instanceof SaplingBlock)
            || !level.isLoaded(center)) return false;
        final int helpers = Math.min(6, RitualManager.helpers(level, center, caster));
        RitualUpkeep.start(level, center, caster, id, definition.radius() + 2 * helpers,
            definition.count() + 5 * helpers, false);
        return true;
    }

    static boolean plantTree(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                             final Identifier id, final int radius) {
        if (!(BuiltInRegistries.BLOCK.getValue(id) instanceof SaplingBlock sapling)) return false;
        final var random = level.getRandom();
        for (int attempt = 0; attempt < 2; attempt++) {
            final int x = random.nextInt(radius * 2) - radius;
            final int z = random.nextInt(radius * 2) - radius;
            if (x * x + z * z > (radius + 1) * (radius + 1)) continue;
            level.levelEvent(null, 2005, center.above(), 0);
            final BlockPos soil = surface(level, center.offset(x, -1, z), 8, true);
            if (soil == null) break;
            final BlockPos pos = soil.above();
            level.levelEvent(null, 2005, pos, 0);
            final BlockState state = sapling.defaultBlockState();
            if (state.canSurvive(level, pos) && MagicBlockProtection.mayReplace(level, pos, caster)) {
                level.setBlockAndUpdate(pos, state);
            }
            // The first dose reaches any plant already on the ground even if planting failed.
            fertilize(level, pos, caster);
            for (int dose = 0; dose < 10 && level.getBlockState(pos).is(sapling); dose++) {
                fertilize(level, pos, caster);
            }
            break;
        }
        return true;
    }

    private static @Nullable BlockPos surface(final ServerLevel level, final BlockPos column, final int height,
        final boolean planting) {
        if (!level.isLoaded(column)) return null;
        // Look at the actual ground first, then alternately above and below it.
        for (int i = 0; i < height * 2 - 1; i++) {
            final int dy = (i & 1) == 0 ? -i / 2 : (i + 1) / 2;
            final BlockPos ground = column.above(dy);
            final BlockState state = level.getBlockState(ground);
            if (planting ? !state.isSolid() : state.isAir()) continue;
            final BlockState above = level.getBlockState(ground.above());
            if (above.isAir() || planting && dy != 0 && above.canBeReplaced() && above.getFluidState().isEmpty()) {
                return ground;
            }
        }
        return null;
    }

    static boolean drainGrowth(
        final ServerLevel level,
        final BlockPos center,
        final @Nullable Player caster,
        final int radius
    ) {
        final long drained = vegetationArea(center, radius)
            .filter(pos -> level.getBlockState(pos).is(WarlockeryTags.Blocks.RITUAL_CROPS))
            .filter(pos -> level.getBlockState(pos).getBlock() instanceof CropBlock)
            .filter(pos -> {
                final var state = level.getBlockState(pos);
                return ((CropBlock) state.getBlock()).getAge(state) > 0;
            })
            .filter(pos -> MagicBlockProtection.mayReplace(level, pos, caster))
            .limit(256)
            .mapToLong(pos -> {
                final CropBlock crop = (CropBlock) level.getBlockState(pos).getBlock();
                level.setBlockAndUpdate(pos, crop.getStateForAge(0));
                return 1L;
            })
            .sum();
        final List<LivingEntity> undead = level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(center).inflate(radius),
            entity -> entity.typeHolder().is(EntityTypeTags.UNDEAD)
        );
        undead.forEach(entity -> entity.heal(Math.min(20.0F, drained * 0.5F)));
        return drained > 0 || !undead.isEmpty();
    }

    static boolean raiseColumn(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final RitualDefinition definition, final BlockPos source) {
        return RitualGeology.lift(level, center, caster, definition, source.equals(center));
    }

    static int fissureHeading(final ServerLevel level, final BlockPos center) {
        final var erosion = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("warlockery", "brew_reagents/erosion_brews"));
        for (final var item : RitualTargets.nearbyItems(level, center)) {
            if (item.getItem().is(erosion)) {
                final BlockPos pos = item.blockPosition();
                final double yaw = Math.atan2(center.getZ() - pos.getZ(), center.getX() - pos.getX());
                return (6 + (int) Math.ceil(yaw * 4 / Math.PI - 0.5)) & 7;
            }
        }
        return 0;
    }

    static boolean createFissure(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius, final int heading) {
        return RitualGeology.fissure(level, center, caster, Math.max(6, radius), heading);
    }

    static boolean raiseVolcano(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius, final BlockPos source) {
        return RitualGeology.volcano(level, center, caster, radius, source.equals(center));
    }

    static int countVolcanicSources(final ServerLevel level, final BlockPos center, final int radius) {
        return RitualGeology.lavaNeighbors(level, center);
    }

    static boolean hellOnEarth(
        final ServerLevel level,
        final BlockPos center,
        final @Nullable Player caster,
        final RitualDefinition definition
    ) {
        return HellRiftData.get(level).open(level, center, caster, definition);
    }

    static boolean transposeOres(final ServerLevel level, final BlockPos center, final @Nullable Player caster, final int radius) {
        final int helpers = Math.clamp(RitualManager.helpers(level, center, caster), 0, 6);
        final int layers = 30 + 5 * helpers;
        final int reach = Math.clamp(radius, 1, 32);
        final var pulse = new java.util.function.BooleanSupplier() {
            private int depth;

            @Override
            public boolean getAsBoolean() {
                final int y = center.getY() - ++depth;
                if (!level.isLoaded(center) || y < level.getMinY()) {
                    return false;
                }
                final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int x = -reach; x <= reach; x++) {
                    for (int z = -reach; z <= reach; z++) {
                        pos.set(center.getX() + x, y, center.getZ() + z);
                        if (!level.isLoaded(pos)) {
                            continue;
                        }
                        final BlockState state = level.getBlockState(pos);
                        final boolean iron = state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
                        final boolean gold = helpers == 6 && (state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE));
                        if (!(iron || gold) || !MagicBlockProtection.mayReplace(level, pos.immutable(), caster)) {
                            continue;
                        }
                        final ItemEntity ore = new ItemEntity(level,
                            center.getX() - reach + level.getRandom().nextInt(2 * reach + 1), center.getY() + 2,
                            center.getZ() - reach + level.getRandom().nextInt(2 * reach + 1), new ItemStack(state.getBlock()));
                        if (level.removeBlock(pos, false) && !level.addFreshEntity(ore) && level.isEmptyBlock(pos)) {
                            level.setBlockAndUpdate(pos, state);
                        }
                    }
                }
                return depth < layers && y > level.getMinY() + 2;
            }
        };
        if (pulse.getAsBoolean()) {
            RitualPulses.schedule(level, 10, pulse);
        }
        return true;
    }

    static boolean iceSphere(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius, final int participants) {
        return RitualWeather.iceSphere(level, center, caster, radius, participants - 1);
    }

    static boolean rainOfToads(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final RitualDefinition definition) {
        return RitualWeather.rainOfToads(level, center, caster, definition);
    }
}
