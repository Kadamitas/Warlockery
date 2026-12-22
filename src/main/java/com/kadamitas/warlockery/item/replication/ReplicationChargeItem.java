package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.entity.illusion.MirrorFollower;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ReplicationChargeItem extends SplashPotionItem {
    public ReplicationChargeItem(final Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.UNCOMMON).component(
            DataComponents.POTION_CONTENTS,
            new PotionContents(Optional.empty(), Optional.of(0xBFEFFF), List.of(), Optional.empty())
        ));
    }

    @Override
    public Component getName(final ItemStack stack) {
        return Component.translatable("item.warlockery.replication_charge");
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final TooltipDisplay display,
        final Consumer<Component> lines, final TooltipFlag flag) {
        SympatheticBinding.read(stack).ifPresent(binding -> lines.accept(Component.literal(binding.targetName())));
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final ServerLevel level,
        final LivingEntity owner,
        final ItemStack stack
    ) {
        return new Charge(level, owner, stack);
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final Level level,
        final Position position,
        final ItemStack stack
    ) {
        return new Charge(level, position.x(), position.y(), position.z(), stack);
    }

    private static final class Charge extends ThrownSplashPotion {
        private Charge(final Level level, final LivingEntity owner, final ItemStack stack) {
            super(level, owner, stack);
        }

        private Charge(final Level level, final double x, final double y, final double z, final ItemStack stack) {
            super(level, x, y, z, stack);
        }

        @Override
        public void shootFromRotation(final Entity thrower, final float pitch, final float yaw,
            final float offset, final float speed, final float spread) {
            final double angle = Math.toRadians(yaw);
            final double horizontal = Math.cos(Math.toRadians(pitch));
            setPos(thrower.getX() - Math.cos(angle) * 0.16, thrower.getEyeY() - 0.1,
                thrower.getZ() - Math.sin(angle) * 0.16);
            shoot(-Math.sin(angle) * horizontal, -Math.sin(Math.toRadians(pitch - 20.0F)),
                Math.cos(angle) * horizontal, 0.75F, 1.0F);
        }

        @Override
        public Vec3 getMovementToShoot(final double x, final double y, final double z,
            final float speed, final float spread) {
            final double deviation = 0.0075F * spread;
            return new Vec3(x, y, z).normalize().add(random.nextGaussian() * deviation,
                random.nextGaussian() * deviation, random.nextGaussian() * deviation).scale(speed);
        }

        @Override
        public void tick() {
            super.tick();
            if (tickCount >= 200 && !isRemoved()) release();
        }

        @Override
        protected void onHit(final HitResult hit) {
            release();
        }

        private void release() {
            if (!(level() instanceof ServerLevel level) || isRemoved()) return;
            spawnAtLocation(level, new ItemStack(ModItems.ALL.get("ingredient_quartz_sphere").get()), 0.5F);
            final MirrorFollower replica = new MirrorFollower(ModEntities.MIRROR_FOLLOWER.get(), level);
            replica.asReplica(level, SympatheticBinding.read(getItem()).orElse(null));
            replica.snapTo(getX(), getY(), getZ());
            if (level.addFreshEntity(replica)) replica.attract(level);
            discard();
        }
    }
}
