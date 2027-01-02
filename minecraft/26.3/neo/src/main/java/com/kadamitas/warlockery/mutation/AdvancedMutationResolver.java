package com.kadamitas.warlockery.mutation;

import com.kadamitas.warlockery.block.GrassperBlock;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.CritterSnarePayload;
import com.kadamitas.warlockery.item.AttunedStoneItem;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class AdvancedMutationResolver {
    private static final int ENTITY_RADIUS = 4;
    private static final int RAY_LENGTH = 3;
    private static final List<Direction> CARDINALS = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    private AdvancedMutationResolver() {
    }

    public static Optional<BlockPos> findCenter(final Level level, final BlockPos clicked) {
        return List.of(clicked, clicked.above(), clicked.below()).stream()
            .filter(position -> level.getBlockState(position).is(AdvancedMutationTags.Blocks.COBWEBS))
            .findFirst();
    }

    public static Outcome attempt(
        final ServerLevel level,
        final BlockPos center,
        final Player player
    ) {
        final MutationContext context = scan(level, center, player);
        final AdvancedMutationAssessment assessment = AdvancedMutationRules.select(context.snapshot());
        if (!assessment.complete()) {
            player.sendOverlayMessage(missingMessage(assessment));
            return new Outcome(assessment.kind(), false, 0, assessment.diagnostic());
        }
        if (!permitted(level, context, assessment.kind(), player)) {
            return new Outcome(assessment.kind(), false, 0, "The mutation site is protected.");
        }
        final int affected = switch (assessment.kind()) {
            case TOAD -> createFromSnares(level, context, context.slimeSnares(), context.toadHosts().getFirst(), "toad");
            case OWL -> createFromSnares(level, context, context.batSnares(), context.wolfHosts().getFirst(), "owl");
            case MINEDRAKE -> createMinedrakes(level, context);
        };
        if (affected == 0) return new Outcome(assessment.kind(), false, 0, "Nothing was transformed.");
        final String diagnostic = "\u2713 " + assessment.kind().displayName() + " mutation created " + affected;
        player.sendOverlayMessage(Component.translatable(
            "message.warlockery.advanced_mutation.created",
            Component.translatable(assessment.kind().translationKey()),
            affected
        ));
        return new Outcome(assessment.kind(), true, affected, diagnostic);
    }

    private static Component missingMessage(final AdvancedMutationAssessment assessment) {
        final MutableComponent details = Component.empty();
        for (int index = 0; index < assessment.missing().size(); index++) {
            if (index > 0) {
                details.append(Component.literal("; "));
            }
            final AdvancedMutationAssessment.MissingCondition condition = assessment.missing().get(index);
            final Component label = Component.translatable(
                "message.warlockery.advanced_mutation.requirement." + condition.id()
            );
            details.append(condition.required() == 1
                ? label
                : Component.translatable(
                    "message.warlockery.advanced_mutation.requirement_count",
                    label,
                    condition.present(),
                    condition.required()
                ));
        }
        return Component.translatable(
            "message.warlockery.advanced_mutation.missing",
            Component.translatable(assessment.kind().translationKey()),
            details
        );
    }

    // Two adjacent snares suffice. Retain the wider four-snare setups, without taking unrelated
    // distant catches when a complete pair has been placed right beside the web.
    private static void selectSnares(final BlockPos center, final List<BlockPos> snares) {
        final var adjacent = snares.stream().filter(pos -> pos.getY() == center.getY() && pos.distManhattan(center) == 1).toList();
        if (adjacent.size() >= 2 || snares.size() < 4) {
            snares.clear();
            snares.addAll(adjacent);
        }
    }

    private static MutationContext scan(final ServerLevel level, final BlockPos center, final Player player) {
        final List<BlockPos> slimeSnares = new ArrayList<>();
        final List<BlockPos> batSnares = new ArrayList<>();
        for (final BlockPos pos : BlockPos.betweenClosed(
            center.offset(-ENTITY_RADIUS, -1, -ENTITY_RADIUS), center.offset(ENTITY_RADIUS, 1, ENTITY_RADIUS)
        )) {
            if (!level.isLoaded(pos)) continue;
            final BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof CritterSnareBlock)) continue;
            if (isSnare(state, AdvancedMutationTags.Blocks.SLIME_SNARES, CritterSnarePayload.SLIME)) {
                slimeSnares.add(pos.immutable());
            } else if (isSnare(state, AdvancedMutationTags.Blocks.BAT_SNARES, CritterSnarePayload.BAT)) {
                batSnares.add(pos.immutable());
            }
        }

        selectSnares(center, slimeSnares);
        selectSnares(center, batSnares);

        final List<BlockPos> mandrakeCrops = new ArrayList<>(4);
        for (final Direction direction : CARDINALS) {
            for (int distance = 1; distance <= RAY_LENGTH; distance++) {
                final BlockPos pos = center.relative(direction, distance);
                if (!level.isLoaded(pos)) break;
                if (!isMatureMandrake(level.getBlockState(pos))) continue;
                mandrakeCrops.add(pos);
                break;
            }
        }
        final List<IngredientSlot> grasspers = new ArrayList<>(4);
        for (int dx = 1; dx >= -1; dx -= 2) {
            for (int dz = 1; dz >= -1; dz -= 2) {
                for (int distance = 1; distance <= RAY_LENGTH; distance++) {
                    final BlockPos pos = center.offset(dx * distance, 0, dz * distance);
                    if (!level.isLoaded(pos)) break;
                    if (!level.getBlockState(pos).is(AdvancedMutationTags.Blocks.GRASSPERS)) continue;
                    grasspers.add(new IngredientSlot(pos, storedIngredient(level, pos).orElse(ItemStack.EMPTY)));
                    break;
                }
            }
        }

        final AABB entityArea = new AABB(center).inflate(ENTITY_RADIUS, 2.0, ENTITY_RADIUS);
        final List<Mob> toadHosts = new ArrayList<>();
        final List<Mob> wolfHosts = new ArrayList<>();
        final List<Mob> creeperHosts = new ArrayList<>();
        final List<Mob> livingMandrakes = new ArrayList<>();
        for (final Mob mob : level.getEntitiesOfClass(Mob.class, entityArea, Mob::isAlive)) {
            if (!SprigArrangements.eligibleHost(mob, player)) continue;
            final var type = mob.typeHolder();
            if (type.is(AdvancedMutationTags.EntityTypes.TOAD_HOSTS)) addHost(toadHosts, mob, center);
            if (type.is(AdvancedMutationTags.EntityTypes.OWL_HOSTS)) addHost(wolfHosts, mob, center);
            if (type.is(AdvancedMutationTags.EntityTypes.CREEPER_HOSTS)) addHost(creeperHosts, mob, center);
            if (type.is(AdvancedMutationTags.EntityTypes.LIVING_MANDRAKES)) addHost(livingMandrakes, mob, center);
        }
        final List<ItemStack> ingredients = grasspers.stream().map(IngredientSlot::stack).toList();
        final AdvancedMutationSnapshot snapshot = new AdvancedMutationSnapshot(
            level.getBlockState(center).is(AdvancedMutationTags.Blocks.COBWEBS),
            level.getFluidState(center.below()).is(AdvancedMutationTags.Fluids.MUTATION_WATER),
            slimeSnares.size(),
            grasspers.size(),
            count(ingredients, AdvancedMutationResolver::isMutandisExtremis),
            count(ingredients, AdvancedMutationResolver::isChargedAttunedStone),
            count(ingredients, stack -> stack.is(AdvancedMutationTags.Items.FOCUSED_WILL)),
            mandrakeCrops.size(),
            toadHosts.size(),
            creeperHosts.size(),
            livingMandrakes.size(),
            batSnares.size(),
            wolfHosts.size()
        );
        return new MutationContext(
            center,
            slimeSnares,
            batSnares,
            mandrakeCrops,
            grasspers,
            toadHosts,
            wolfHosts,
            creeperHosts,
            livingMandrakes,
            snapshot
        );
    }

    // The ritual consumes only the nearest host, with ties kept in encounter order.
    private static void addHost(final List<Mob> hosts, final Mob mob, final BlockPos center) {
        if (!hosts.isEmpty()) {
            final double x = center.getX() + 0.5;
            final double y = center.getY() + 0.5;
            final double z = center.getZ() + 0.5;
            if (mob.distanceToSqr(x, y, z) < hosts.getFirst().distanceToSqr(x, y, z)) {
                final Mob previous = hosts.set(0, mob);
                hosts.add(previous);
                return;
            }
        }
        hosts.add(mob);
    }

    private static boolean isSnare(
        final BlockState state,
        final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag,
        final CritterSnarePayload payload
    ) {
        if (!state.is(tag)) {
            return false;
        }
        return state.getValue(CritterSnareBlock.PAYLOAD) == payload;
    }

    private static boolean isMatureMandrake(final BlockState state) {
        return state.is(AdvancedMutationTags.Blocks.MANDRAKE_CROPS)
            && state.getBlock() instanceof CropBlock crop
            && crop.isMaxAge(state);
    }

    private static boolean isMutandisExtremis(final ItemStack stack) {
        return stack.is(AdvancedMutationTags.Items.MUTANDIS_EXTREMIS);
    }

    static boolean isChargedAttunedStone(final ItemStack stack) {
        return stack.is(AdvancedMutationTags.Items.CHARGED_ATTUNED_STONES)
            && (!(stack.getItem() instanceof AttunedStoneItem) || AttunedStoneItem.storedPower(stack) > 0);
    }

    private static int count(
        final List<ItemStack> stacks,
        final java.util.function.Predicate<ItemStack> predicate
    ) {
        return Math.toIntExact(stacks.stream().filter(predicate).count());
    }

    private static Optional<ItemStack> storedIngredient(final ServerLevel level, final BlockPos pos) {
        if (level.getBlockState(pos).getBlock() instanceof GrassperBlock) {
            return GrassperBlock.storedItem(level, pos);
        }
        return itemHandlers(level, pos).stream()
            .map(handler -> firstStack(handler, false))
            .flatMap(Optional::stream)
            .findFirst();
    }

    private static Optional<ItemStack> firstStack(
        final ResourceHandler<ItemResource> handler,
        final boolean extract
    ) {
        for (int slot = 0; slot < handler.size(); slot++) {
            final ItemResource resource = handler.getResource(slot);
            if (!resource.isEmpty() && handler.getAmountAsLong(slot) > 0L) {
                if (!extract) {
                    return Optional.of(resource.toStack());
                }
                try (Transaction transaction = Transaction.openRoot()) {
                    final int extracted = handler.extract(slot, resource, 1, transaction);
                    if (extracted > 0) {
                        transaction.commit();
                        return Optional.of(resource.toStack(extracted));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static List<ResourceHandler<ItemResource>> itemHandlers(
        final ServerLevel level,
        final BlockPos position
    ) {
        final BlockEntity blockEntity = level.getBlockEntity(position);
        if (blockEntity == null) {
            return List.of();
        }
        final BlockState state = level.getBlockState(position);
        final List<ResourceHandler<ItemResource>> handlers = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            final ResourceHandler<ItemResource> handler = level.getCapability(
                Capabilities.Item.BLOCK,
                position,
                state,
                blockEntity,
                direction
            );
            if (handler != null && handlers.stream().noneMatch(existing -> existing == handler)) {
                handlers.add(handler);
            }
        }
        return List.copyOf(handlers);
    }

    private static boolean permitted(final ServerLevel level, final MutationContext context,
                                     final AdvancedMutationKind kind, final Player player) {
        if (!MagicBlockProtection.mayReplace(level, context.center(), player)) return false;
        final List<BlockPos> inputs = switch (kind) {
            case TOAD -> context.slimeSnares();
            case OWL -> context.batSnares();
            case MINEDRAKE -> context.mandrakeCrops();
        };
        final List<Mob> hosts = switch (kind) {
            case TOAD -> List.of(context.toadHosts().getFirst());
            case OWL -> List.of(context.wolfHosts().getFirst());
            case MINEDRAKE -> List.of(context.creeperHosts().getFirst(), context.livingMandrakes().getFirst());
        };
        for (final BlockPos pos : inputs) if (!MagicBlockProtection.mayReplace(level, pos, player)) return false;
        for (final IngredientSlot slot : context.grasspers()) {
            if (!MagicBlockProtection.mayUse(level, slot.position(), player)) return false;
        }
        for (final Mob host : hosts) if (!MagicBlockProtection.mayUse(level, host.blockPosition(), player)) return false;
        return true;
    }

    private static int createFromSnares(final ServerLevel level, final MutationContext context,
                                       final List<BlockPos> snares, final Mob host, final String id) {
        final List<Mob> spawned = new ArrayList<>(snares.size());
        for (final BlockPos pos : snares) {
            final Entity entity = ModEntities.ALL.get(id).get().create(level, EntitySpawnReason.EVENT);
            if (entity instanceof Mob mob) {
                mob.snapTo(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5);
                mob.setPersistenceRequired();
                if (level.addFreshEntity(mob)) {
                    spawned.add(mob);
                    continue;
                }
            }
            spawned.forEach(Mob::discard);
            return 0;
        }
        consumeWeb(level, context.center());
        context.grasspers().forEach(slot -> consumeIngredient(level, slot.position()));
        host.discard();
        snares.forEach(pos -> clearSnare(level, pos));
        return spawned.size();
    }

    private static int createMinedrakes(final ServerLevel level, final MutationContext context) {
        consumeWeb(level, context.center());
        context.grasspers().forEach(slot -> consumeIngredient(level, slot.position()));
        context.creeperHosts().getFirst().discard();
        context.livingMandrakes().getFirst().discard();
        final BlockState minedrake = ModBlocks.ALL.get("dreamroot").get().defaultBlockState();
        return Math.toIntExact(context.mandrakeCrops().stream()
            .filter(position -> level.setBlockAndUpdate(position, minedrake))
            .count());
    }

    private static void consumeWeb(final ServerLevel level, final BlockPos center) {
        level.setBlockAndUpdate(center, Blocks.AIR.defaultBlockState());
    }

    private static void clearSnare(final ServerLevel level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CritterSnareBlock) {
            level.setBlockAndUpdate(pos, state.setValue(CritterSnareBlock.PAYLOAD, CritterSnarePayload.EMPTY));
        } else {
            level.destroyBlock(pos, false);
        }
    }

    private static void consumeIngredient(final ServerLevel level, final BlockPos pos) {
        if (level.getBlockState(pos).getBlock() instanceof GrassperBlock) {
            GrassperBlock.takeStoredItem(level, pos);
            return;
        }
        itemHandlers(level, pos).stream()
            .map(handler -> firstStack(handler, true))
            .flatMap(Optional::stream)
            .findFirst();
    }

    public record Outcome(
        AdvancedMutationKind kind,
        boolean success,
        int affected,
        String diagnostic
    ) {
        public Outcome {
            if (affected < 0 || diagnostic.isBlank()) {
                throw new IllegalArgumentException("Mutation outcomes require a diagnostic and nonnegative count");
            }
        }
    }

    private record IngredientSlot(BlockPos position, ItemStack stack) {
    }

    private record MutationContext(
        BlockPos center,
        List<BlockPos> slimeSnares,
        List<BlockPos> batSnares,
        List<BlockPos> mandrakeCrops,
        List<IngredientSlot> grasspers,
        List<Mob> toadHosts,
        List<Mob> wolfHosts,
        List<Mob> creeperHosts,
        List<Mob> livingMandrakes,
        AdvancedMutationSnapshot snapshot
    ) {
    }
}
