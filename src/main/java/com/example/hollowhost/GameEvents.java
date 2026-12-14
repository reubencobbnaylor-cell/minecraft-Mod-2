package com.example.hollowhost;

import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class GameEvents {

    /** Once he has noticed you, he returns every night. */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer sp)) return;
        if (sp.tickCount % 100 != 0) return;
        ServerLevel lvl = sp.serverLevel();
        if (lvl.dimension() != Level.OVERWORLD) return;
        CompoundTag data = sp.getPersistentData();
        if (!data.getBoolean(HollowHostMod.TAG_HUNTED)) return;
        long time = lvl.getDayTime();
        long tod = time % 24000L;
        if (tod < 13500L || tod > 22000L) return;
        long night = time / 24000L + 1;
        if (data.getLong(HollowHostMod.TAG_LAST_NIGHT) == night) return;
        if (hasHunter(lvl, sp)) return;
        if (spawnHunter(lvl, sp, false)) data.putLong(HollowHostMod.TAG_LAST_NIGHT, night);
    }

    static boolean hasHunter(ServerLevel lvl, ServerPlayer sp) {
        List<HollowManEntity> l = lvl.getEntitiesOfClass(HollowManEntity.class, sp.getBoundingBox().inflate(200),
                h -> sp.getUUID().equals(h.getHuntTarget()));
        return !l.isEmpty();
    }

    static boolean spawnHunter(ServerLevel lvl, ServerPlayer p, boolean forced) {
        RandomSource r = lvl.random;
        for (int i = 0; i < 16; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double d = 26 + r.nextInt(14);
            int x = (int) (p.getX() + Math.cos(ang) * d), z = (int) (p.getZ() + Math.sin(ang) * d);
            if (!lvl.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos g = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!lvl.getFluidState(g.below()).isEmpty()) continue;
            HollowManEntity m = HollowHostMod.HOLLOW_MAN.get().create(lvl);
            if (m == null) return false;
            m.moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, r.nextFloat() * 360f, 0f);
            m.startHunting(p.getUUID(), forced);
            lvl.addFreshEntity(m);
            return true;
        }
        return false;
    }

    /** Opening the door while he is knocking = answering it. */
    @SubscribeEvent
    public void onDoor(PlayerInteractEvent.RightClickBlock e) {
        if (e.getLevel().isClientSide() || e.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        if (!(e.getLevel().getBlockState(e.getPos()).getBlock() instanceof DoorBlock)) return;
        BlockPos door = e.getPos();
        List<HollowManEntity> l = e.getLevel().getEntitiesOfClass(HollowManEntity.class, sp.getBoundingBox().inflate(8),
                h -> h.getState() == HollowManEntity.KNOCK && sp.getUUID().equals(h.getHuntTarget()));
        if (!l.isEmpty()) {
            if (e.getLevel().getBlockState(door).getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) door = door.below();
            l.get(0).onDoorOpened(sp, door);
        }
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone e) {
        CompoundTag o = e.getOriginal().getPersistentData(), n = e.getEntity().getPersistentData();
        if (o.contains(HollowHostMod.TAG_HUNTED)) n.putBoolean(HollowHostMod.TAG_HUNTED, o.getBoolean(HollowHostMod.TAG_HUNTED));
        if (o.contains(HollowHostMod.TAG_LAST_NIGHT)) n.putLong(HollowHostMod.TAG_LAST_NIGHT, o.getLong(HollowHostMod.TAG_LAST_NIGHT));
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("hollowhost").requires(s -> s.hasPermission(2))
                .then(Commands.literal("house").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    HouseBuilder.build(p.serverLevel(), p.blockPosition().getX() - 7, p.blockPosition().getZ() - 18,
                            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, true);
                    c.getSource().sendSuccess(() -> Component.literal("The house stands to the north."), false);
                    return 1;
                }))
                .then(Commands.literal("hunt").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.getPersistentData().putBoolean(HollowHostMod.TAG_HUNTED, true);
                    boolean ok = spawnHunter(p.serverLevel(), p, true);
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "He is coming." : "Couldn't find a spot."), false);
                    return ok ? 1 : 0;
                })));
    }
}
