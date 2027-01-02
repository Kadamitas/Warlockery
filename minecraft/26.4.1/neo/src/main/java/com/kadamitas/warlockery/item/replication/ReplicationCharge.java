package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.entity.illusion.MirrorFollower;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.ThrownCharge;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public final class ReplicationCharge extends ThrownCharge {
    public ReplicationCharge(final EntityType<? extends ReplicationCharge> type, final Level level) {
        super(type, level);
    }

    ReplicationCharge(final Level level, final LivingEntity owner, final ItemStack stack) {
        super(ModEntities.REPLICATION_CHARGE.get(), level, owner, stack);
    }

    ReplicationCharge(final Level level, final double x, final double y, final double z, final ItemStack stack) {
        super(ModEntities.REPLICATION_CHARGE.get(), level, x, y, z, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ALL.get("replication_charge").get();
    }

    @Override
    protected void onHit(final HitResult hit) {
        if (level() instanceof ServerLevel level) release(level);
    }

    @Override
    protected void onRelease(final ServerLevel level) {
        final MirrorFollower replica = new MirrorFollower(ModEntities.MIRROR_FOLLOWER.get(), level);
        replica.asReplica(level, SympatheticBinding.read(getItem()).orElse(null));
        replica.snapTo(getX(), getY(), getZ());
        if (level.addFreshEntity(replica)) replica.attract(level);
    }
}
