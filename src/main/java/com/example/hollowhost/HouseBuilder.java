package com.example.hollowhost;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Two-storey white colonial: blue door + shutters, grey roof, brick path, flower beds.
 * Local coords: lx 0..14 (west->east), lz 0..10 (north->south, front door on lz=10), ly 0 = floor level.
 * Floor 1 = y1..3, slab y4, floor 2 = y5..7, roof from y8.
 */
public final class HouseBuilder {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WALL = Blocks.WHITE_CONCRETE.defaultBlockState();
    private static final BlockState SHUTTER = Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState FLOOR = Blocks.DARK_OAK_PLANKS.defaultBlockState();
    private static final BlockState FLOOR2 = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState ROOF = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState FOUND = Blocks.STONE_BRICKS.defaultBlockState();

    private final LevelAccessor lv;
    private final int x0, y0, z0;
    private final RandomSource rnd;

    private HouseBuilder(LevelAccessor lv, int x0, int y0, int z0) {
        this.lv = lv; this.x0 = x0; this.y0 = y0; this.z0 = z0; this.rnd = lv.getRandom();
    }

    public static boolean build(LevelAccessor lv, int x0, int z0, Heightmap.Types hm, boolean force) {
        int[][] pts = {{0, 0}, {14, 0}, {0, 15}, {14, 15}, {7, 5}, {7, 15}};
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int[] p : pts) {
            int h = lv.getHeight(hm, x0 + p[0], z0 + p[1]);
            min = Math.min(min, h); max = Math.max(max, h);
            if (!force && !lv.getFluidState(new BlockPos(x0 + p[0], h - 1, z0 + p[1])).isEmpty()) return false;
        }
        if (!force && max - min > 4) return false;
        new HouseBuilder(lv, x0, max - 1, z0).construct();
        return true;
    }

    // ---------- helpers ----------
    private BlockPos at(int lx, int ly, int lz) { return new BlockPos(x0 + lx, y0 + ly, z0 + lz); }
    private void set(int lx, int ly, int lz, BlockState s) { lv.setBlock(at(lx, ly, lz), s, 2); }
    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(x, y, z, s);
    }
    private BlockState stairs(Block b, Direction d) { return b.defaultBlockState().setValue(StairBlock.FACING, d); }
    private BlockState candle(int n) { return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true); }
    private BlockState hanging(Block lantern) { return lantern.defaultBlockState().setValue(LanternBlock.HANGING, true); }
    private void door(int lx, int ly, int lz, Direction facing, Block door) {
        BlockState lower = door.defaultBlockState().setValue(DoorBlock.FACING, facing)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT)
                .setValue(DoorBlock.OPEN, false).setValue(DoorBlock.POWERED, false);
        set(lx, ly, lz, lower);
        set(lx, ly + 1, lz, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }
    private void window(int x1, int x2, int y1, int y2, int lz, boolean shutters) {
        fill(x1, y1, lz, x2, y2, lz, GLASS);
        if (shutters) { fill(x1 - 1, y1, lz, x1 - 1, y2, lz, SHUTTER); fill(x2 + 1, y1, lz, x2 + 1, y2, lz, SHUTTER); }
    }
    private void sideWindow(int lx, int z1, int z2, int y1, int y2) { fill(lx, y1, z1, lx, y2, z2, GLASS); }
    private void bed(int lx, int ly, int footZ) {
        BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT);
        set(lx, ly, footZ, foot);
        set(lx, ly, footZ - 1, foot.setValue(BedBlock.PART, BedPart.HEAD));
    }

    // ---------- construction ----------
    private void construct() {
        // 1. ground prep: foundation, floor, clear air
        for (int lx = 0; lx <= 14; lx++) for (int lz = 0; lz <= 15; lz++) {
            boolean house = lz <= 10;
            for (int y = -1; y >= -10; y--) {
                if (lv.getBlockState(at(lx, y, lz)).canOcclude()) break;
                set(lx, y, lz, house ? FOUND : Blocks.DIRT.defaultBlockState());
            }
            set(lx, 0, lz, house ? FLOOR : Blocks.GRASS_BLOCK.defaultBlockState());
            int top = house ? 16 : 7;
            for (int y = 1; y <= top; y++) set(lx, y, lz, AIR);
        }

        // 2. exterior shell
        for (int y = 1; y <= 7; y++) for (int lx = 0; lx <= 14; lx++) for (int lz = 0; lz <= 10; lz++)
            if (lx == 0 || lx == 14 || lz == 0 || lz == 10) set(lx, y, lz, WALL);

        // 3. upper floor slab (with stairwell hole added below)
        fill(1, 4, 1, 13, 4, 9, FLOOR2);

        // 4. gable roof, solid prism, white gable ends
        for (int lz = 0; lz <= 10; lz++) {
            int k = Math.min(lz, 10 - lz);
            for (int lx = 0; lx <= 14; lx++) {
                BlockState solid = (lx == 0 || lx == 14) ? WALL : ROOF;
                for (int y = 8; y < 8 + k; y++) set(lx, y, lz, solid);
                if (lz < 5) set(lx, 8 + k, lz, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.SOUTH));
                else if (lz > 5) set(lx, 8 + k, lz, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.NORTH));
                else set(lx, 8 + k, lz, solid);
            }
        }
        fill(12, 10, 2, 12, 14, 2, Blocks.BRICKS.defaultBlockState()); // chimney

        // 5. interior partitions (x=5 and x=9), both floors
        for (int lz = 1; lz <= 9; lz++) for (int y : new int[]{1, 2, 3, 5, 6, 7}) { set(5, y, lz, WALL); set(9, y, lz, WALL); }
        // floor 1 open doorways
        fill(5, 1, 6, 5, 2, 6, AIR); fill(9, 1, 6, 9, 2, 6, AIR);
        // floor 2 bedroom + nursery doors (right at the top of the stairs)
        fill(5, 5, 3, 5, 6, 3, AIR); fill(9, 5, 3, 9, 6, 3, AIR);
        door(5, 5, 3, Direction.WEST, Blocks.OAK_DOOR);
        door(9, 5, 3, Direction.EAST, Blocks.OAK_DOOR);

        // 6. staircase in the foyer (x=8), rising north; hole in the slab
        fill(8, 4, 5, 8, 4, 7, AIR);
        set(8, 1, 7, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        set(8, 2, 6, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        set(8, 3, 5, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        set(8, 4, 4, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        for (int z = 5; z <= 7; z++) set(7, 5, z, Blocks.SPRUCE_FENCE.defaultBlockState());
        set(8, 5, 8, Blocks.SPRUCE_FENCE.defaultBlockState());

        // 7. front door, windows, shutters
        door(7, 1, 10, Direction.NORTH, Blocks.WARPED_DOOR);
        window(2, 3, 2, 3, 10, true);  window(11, 12, 2, 3, 10, true);
        window(2, 3, 6, 7, 10, true);  window(7, 7, 6, 7, 10, true);  window(11, 12, 6, 7, 10, true);
        window(3, 4, 2, 3, 0, false);  window(10, 11, 2, 3, 0, false);
        window(3, 4, 6, 7, 0, false);  window(10, 11, 6, 7, 0, false);
        for (int lx : new int[]{0, 14}) for (int[] zz : new int[][]{{3, 4}, {7, 8}}) {
            sideWindow(lx, zz[0], zz[1], 2, 3); sideWindow(lx, zz[0], zz[1], 6, 7);
        }

        // 8. porch with white columns, brick path, garden
        fill(6, 0, 11, 8, 0, 11, Blocks.BRICKS.defaultBlockState());
        for (int y = 1; y <= 3; y++) { set(6, y, 11, Blocks.QUARTZ_PILLAR.defaultBlockState()); set(8, y, 11, Blocks.QUARTZ_PILLAR.defaultBlockState()); }
        fill(5, 4, 11, 9, 4, 11, Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState());
        set(7, 3, 11, hanging(Blocks.SOUL_LANTERN));
        for (int z = 12; z <= 15; z++) set(7, 0, z, Blocks.BRICKS.defaultBlockState());
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        Block[] flowers = {Blocks.PINK_TULIP, Blocks.RED_TULIP, Blocks.ALLIUM, Blocks.POPPY, Blocks.OXEYE_DAISY};
        for (int lx = 1; lx <= 13; lx++) {
            if (lx >= 5 && lx <= 9) continue;
            set(lx, 1, 11, leaves);
            if (rnd.nextFloat() < 0.8f) set(lx, 1, 12, flowers[rnd.nextInt(flowers.length)].defaultBlockState());
            if (rnd.nextFloat() < 0.4f) set(lx, 1, 13, flowers[rnd.nextInt(flowers.length)].defaultBlockState());
        }

        // 9. furnishing + dim light
        // living room (west, floor 1)
        fill(1, 1, 2, 1, 2, 4, Blocks.BOOKSHELF.defaultBlockState());
        for (int x = 2; x <= 4; x++) set(x, 1, 9, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        set(3, 1, 6, Blocks.BARREL.defaultBlockState()); set(3, 2, 6, candle(2));
        set(2, 3, 5, hanging(Blocks.SOUL_LANTERN));
        // kitchen (east, floor 1)
        set(13, 1, 1, Blocks.CAULDRON.defaultBlockState()); set(13, 1, 2, Blocks.FURNACE.defaultBlockState());
        set(13, 1, 3, Blocks.SMOKER.defaultBlockState()); set(13, 1, 4, Blocks.CRAFTING_TABLE.defaultBlockState());
        set(11, 1, 7, Blocks.BARREL.defaultBlockState()); set(11, 2, 7, candle(1));
        set(10, 1, 7, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST)); set(12, 1, 7, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
        set(12, 3, 5, hanging(Blocks.SOUL_LANTERN));
        // foyer
        set(7, 3, 5, hanging(Blocks.SOUL_LANTERN));
        // upstairs hall
        set(7, 7, 5, hanging(Blocks.SOUL_LANTERN));
        // west bedroom (floor 2)
        bed(2, 5, 8);
        fill(1, 5, 2, 1, 6, 2, Blocks.BOOKSHELF.defaultBlockState());
        set(3, 5, 7, Blocks.BARREL.defaultBlockState()); set(3, 6, 7, candle(1));
        // nursery (east, floor 2) - where he sits
        fill(13, 5, 1, 13, 6, 1, Blocks.BOOKSHELF.defaultBlockState());
        set(13, 5, 8, Blocks.NOTE_BLOCK.defaultBlockState()); set(13, 6, 8, candle(2));
        set(10, 5, 8, Blocks.CHEST.defaultBlockState());
        set(11, 7, 5, hanging(Blocks.SOUL_LANTERN));
        set(11, 5, 1, Blocks.BARREL.defaultBlockState()); set(11, 6, 1, candle(3));

        // 10. residents
        if (lv instanceof ServerLevelAccessor sla) {
            HollowManEntity man = HollowHostMod.HOLLOW_MAN.get().create(sla.getLevel());
            if (man != null) {
                man.moveTo(x0 + 12.5, y0 + 5, z0 + 6.4, 180f, 0f);
                man.setSitYaw(180f);
                man.setPersistenceRequired();
                sla.addFreshEntityWithPassengers(man);
            }
            Villager kid = EntityType.VILLAGER.create(sla.getLevel());
            if (kid != null) {
                kid.setAge(-24000);
                kid.setNoAi(true); kid.setSilent(true); kid.setInvulnerable(true); kid.setPersistenceRequired();
                kid.moveTo(x0 + 12.5, y0 + 5, z0 + 4.3, 0f, 0f);
                kid.setYHeadRot(0f);
                sla.addFreshEntityWithPassengers(kid);
            }
        }
    }
}
