package com.lwt.tripod.item;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.entity.TripodWalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Places a tripod walker when the core is used on a block. */
public final class TripodCoreItem extends Item {
    public TripodCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player == null) {
            return InteractionResult.PASS;
        }

        BlockPos spawnPos = context.getClickedPos().relative(context.getClickedFace());
        TripodWalkerEntity walker = new TripodWalkerEntity(
            LwtMod.TRIPOD_WALKER.get(), level
        );
        walker.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
            player.getYRot(), 0.0F);
        if (!level.addFreshEntity(walker)) {
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
