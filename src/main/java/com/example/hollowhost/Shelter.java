package com.example.hollowhost;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Decides whether a player is "inside a house": roof overhead, walls around, and an exterior door. */
public final class Shelter {
    private Shelter() {}

    public static boolean isSheltered(Level lvl, Player p) {
        BlockPos head = BlockPos.containing(p.getEyePosition());
        boolean roof = false;
        for (int dy = 1; dy <= 12 && !roof; dy++) {
            BlockPos q = head.above(dy);
            roof = !lvl.getBlockState(q).getCollisionShape(lvl, q).isEmpty();
        }
        if (!roof) return false;
        int hits = 0;
        Vec3 from = p.getEyePosition();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            Vec3 to = from.add(Math.cos(a) * 12, 0, Math.sin(a) * 12);
            BlockHitResult r = lvl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (r.getType() == HitResult.Type.BLOCK) hits++;
        }
        if (hits < 7) return false;
        return findDoor(lvl, p) != null;
    }

    /** Nearest closed exterior door (lower half) within reach of the player, or null. */
    public static BlockPos findDoor(Level lvl, Player p) {
        BlockPos c = p.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-9, -3, -9), c.offset(9, 3, 9))) {
            BlockState s = lvl.getBlockState(q);
            if (!(s.getBlock() instanceof DoorBlock)) continue;
            if (s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER || s.getValue(DoorBlock.OPEN)) continue;
            BlockPos out = outside(lvl, q.immutable(), p);
            if (!isOutdoors(lvl, q, out)) continue;
            double d = q.distSqr(c);
            if (d < bestD) { bestD = d; best = q.immutable(); }
        }
        return best;
    }

    /** The tile on the far side of the door from the player: where he stands to knock. */
    public static BlockPos outside(Level lvl, BlockPos door, Player p) {
        Direction f = lvl.getBlockState(door).getValue(DoorBlock.FACING);
        BlockPos a = door.relative(f), b = door.relative(f.getOpposite());
        BlockPos pp = p.blockPosition();
        return pp.distSqr(a) > pp.distSqr(b) ? a : b;
    }

    private static boolean isOutdoors(Level lvl, BlockPos door, BlockPos out) {
        Direction dir = Direction.getNearest(out.getX() - door.getX(), 0, out.getZ() - door.getZ());
        return lvl.canSeeSky(out) || lvl.canSeeSky(out.relative(dir, 2));
    }
}
