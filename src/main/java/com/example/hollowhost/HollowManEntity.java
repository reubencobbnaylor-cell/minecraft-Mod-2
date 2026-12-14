package com.example.hollowhost;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The Hollow Host.
 * SIT -> TURN -> RISE -> APPROACH -> (player sprints) FLIP -> CHASE.
 * Night hunts: STALK -> KNOCK (if you are sheltered) -> GRAB when you open the door.
 * Hit an arm or leg: it comes off, he becomes invulnerable (REGROW), regrows it, then CHASEs again.
 */
public class HollowManEntity extends Monster {
    public static final int SIT = 0, TURN = 1, RISE = 2, APPROACH = 3, FLIP = 4, CHASE = 5, STALK = 6, KNOCK = 7, GRAB = 8, REGROW = 9;
    public static final int REGROW_TICKS = 90;
    // ---- tuning ----
    private static final double CHASE_SPEED = 1.0;      // x movement attribute (0.30)
    private static final double APPROACH_SPEED = 0.30;
    private static final double STALK_SPEED = 0.85;

    private static final EntityDataAccessor<Integer> D_STATE = SynchedEntityData.defineId(HollowManEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> D_TIME = SynchedEntityData.defineId(HollowManEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> D_LIMBS = SynchedEntityData.defineId(HollowManEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> D_REGROW = SynchedEntityData.defineId(HollowManEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> D_FLIPPED = SynchedEntityData.defineId(HollowManEntity.class, EntityDataSerializers.BOOLEAN);
    private static final float[] PENTATONIC = {0.75f, 0.84f, 0.94f, 1.12f, 1.26f, 1.5f, 1.68f};

    private UUID huntTarget;
    private boolean forced;
    private UUID grabbed;
    private int grabStage;
    private BlockPos doorPos, standPos;
    private int knockRounds, lostTicks;
    private float sitYaw = 180f;

    public HollowManEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
        if (getNavigation() instanceof GroundPathNavigation g) g.setCanOpenDoors(true);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(HollowHostMod.DOLL.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300).add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.ATTACK_DAMAGE, 4);
    }

    @Override protected void registerGoals() { this.goalSelector.addGoal(1, new OpenDoorGoal(this, false)); }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(D_STATE, SIT); entityData.define(D_TIME, 0); entityData.define(D_LIMBS, 15);
        entityData.define(D_REGROW, -1); entityData.define(D_FLIPPED, false);
    }

    // ---- accessors (also read by the client model) ----
    public int getState() { return entityData.get(D_STATE); }
    public int getStateTime() { return entityData.get(D_TIME); }
    public int getLimbs() { return entityData.get(D_LIMBS); }
    public int getRegrowLimb() { return entityData.get(D_REGROW); }
    public boolean isFlipped() { return entityData.get(D_FLIPPED); }
    public float getRegrowProgress() { return getState() == REGROW ? Mth.clamp(getStateTime() / (float) REGROW_TICKS, 0f, 1f) : 0f; }
    public UUID getHuntTarget() { return huntTarget; }
    public void setSitYaw(float y) { sitYaw = y; setYRot(y); yBodyRot = y; yHeadRot = y; }
    private void setState(int s) { entityData.set(D_STATE, s); entityData.set(D_TIME, 0); }

    public void startHunting(UUID target, boolean forced) {
        this.huntTarget = target; this.forced = forced;
        entityData.set(D_FLIPPED, false);
        setState(STALK);
    }

    // ---- damage: he can't be killed, only dismembered ----
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide) return false;
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(src, amount); // /kill, void
        if (getState() == REGROW) return false;
        Entity att = src.getEntity();
        if (att instanceof LivingEntity le) dismember(le, src);
        return false;
    }

    private void dismember(LivingEntity attacker, DamageSource src) {
        Vec3 eye = attacker.getEyePosition();
        Vec3 end = eye.add(attacker.getViewVector(1f).scale(7));
        Optional<Vec3> clip = getBoundingBox().clip(eye, end);
        Vec3 hit = clip.orElseGet(() -> src.getDirectEntity() != null ? src.getDirectEntity().position() : position().add(0, getBbHeight() * 0.5, 0));
        double rel = (hit.y - getY()) / getBbHeight();
        if (rel > 0.82) return;                          // never the head
        boolean leg = rel < 0.42;
        double yaw = Math.toRadians(yBodyRot);
        boolean left = ((hit.x - getX()) * Math.cos(yaw) + (hit.z - getZ()) * Math.sin(yaw)) > 0;
        int idx = leg ? (left ? 3 : 2) : (left ? 1 : 0);  // 0 R arm, 1 L arm, 2 R leg, 3 L leg

        entityData.set(D_LIMBS, getLimbs() & ~(1 << idx));
        entityData.set(D_REGROW, idx);
        if (idx == 0) setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY); // drops the doll
        entityData.set(D_FLIPPED, true);
        releaseGrab();
        markHunted(attacker);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.55f, 0.02f, 0.02f), 1.6f), hit.x, hit.y, hit.z, 30, 0.18, 0.18, 0.18, 0.02);
            snd(SoundEvents.BONE_BLOCK_BREAK, 1.6f, 0.6f);
            snd(SoundEvents.ENDERMAN_SCREAM, 1.2f, 0.4f);
        }
        stopMoving();
        setState(REGROW);
    }

    // ---- main loop ----
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !(level() instanceof ServerLevel sl)) return;
        int t = getStateTime() + 1;
        entityData.set(D_TIME, t);
        switch (getState()) {
            case SIT -> tickSit(sl);
            case TURN -> tickTurn(sl, t);
            case RISE -> tickRise(sl, t);
            case APPROACH -> tickApproach(sl);
            case FLIP -> tickFlip(sl, t);
            case CHASE -> tickChase(sl, t);
            case STALK -> tickStalk(sl, t);
            case KNOCK -> tickKnock(sl, t);
            case GRAB -> tickGrab(sl, t);
            case REGROW -> tickRegrow(sl, t);
            default -> {}
        }
    }

    private void tickSit(ServerLevel sl) {
        stopMoving();
        setYRot(sitYaw); yBodyRot = sitYaw; yHeadRot = sitYaw;
        Player p = level().getNearestPlayer(this, 28);
        if (p == null) return;
        // "playing": a music-box melody, a child's giggle, a low murmur
        if (tickCount % 14 == 0 && random.nextFloat() < 0.55f)
            snd(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3f, PENTATONIC[random.nextInt(PENTATONIC.length)]);
        if (tickCount % 85 == 0) snd(SoundEvents.VILLAGER_YES, 0.9f, 1.9f);
        if (tickCount % 230 == 0) snd(SoundEvents.VILLAGER_AMBIENT, 0.8f, 0.55f);
        if (p.distanceToSqr(this) < 16 * 16 && (isLookedAtBy(p) || p.distanceToSqr(this) < 9)) {
            snd(SoundEvents.WARDEN_HEARTBEAT, 2f, 0.7f);
            setState(TURN);
        }
    }

    private void tickTurn(ServerLevel sl, int t) {
        stopMoving();
        Player p = focus();
        if (p != null) faceTowards(p.getX(), p.getZ(), 2.0f);   // slow, deliberate
        if (t >= 75) { snd(SoundEvents.ENDERMAN_STARE, 1.5f, 0.5f); setState(RISE); }
    }

    private void tickRise(ServerLevel sl, int t) {
        stopMoving();
        Player p = focus();
        if (p != null) faceTowards(p.getX(), p.getZ(), 6f);
        if (t >= 45) setState(APPROACH);
    }

    private void tickApproach(ServerLevel sl) {
        Player p = focus();
        if (p == null) return;
        faceTowards(p.getX(), p.getZ(), 10f);
        getNavigation().moveTo(p, APPROACH_SPEED);
        if (p.isSprinting() || distanceToSqr(p) < 3.4 * 3.4) setState(FLIP);
    }

    private void tickFlip(ServerLevel sl, int t) {
        stopMoving();
        Player p = focus();
        if (p != null) faceTowards(p.getX(), p.getZ(), 25f);
        if (t == 1) {
            entityData.set(D_FLIPPED, true);
            snd(SoundEvents.ENDERMAN_SCREAM, 3f, 0.4f);
            snd(SoundEvents.WARDEN_ROAR, 1.5f, 0.8f);
            if (p != null) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0));
        }
        if (t >= 32) { markHunted(p); setState(CHASE); }
    }

    private void tickChase(ServerLevel sl, int t) {
        if (vanishAtDawn(sl)) return;
        Player p = focus();
        if (p == null || !p.isAlive()) { if (++lostTicks > 400 && huntTarget != null) discard(); return; }
        lostTicks = 0;
        getNavigation().moveTo(p, CHASE_SPEED);
        getLookControl().setLookAt(p, 40f, 40f);
        if (tickCount % 40 == 0) snd(SoundEvents.WARDEN_HEARTBEAT, 1.5f, 0.9f);
        if (distanceToSqr(p) < 2.6 * 2.6 && hasLineOfSight(p) && !p.isSpectator()) grab(p);
    }

    private void tickStalk(ServerLevel sl, int t) {
        if (vanishAtDawn(sl)) return;
        Player p = focus();
        if (p == null) { if (t > 1200) discard(); return; }
        if (t % 10 == 0) {
            BlockPos door = Shelter.isSheltered(sl, p) ? Shelter.findDoor(sl, p) : null;
            if (door != null) {
                doorPos = door;
                standPos = Shelter.outside(sl, door, p);
            } else {
                doorPos = null; standPos = null;
            }
        }
        if (standPos != null) {
            getNavigation().moveTo(standPos.getX() + 0.5, standPos.getY(), standPos.getZ() + 0.5, STALK_SPEED);
            if (distanceToSqr(standPos.getX() + 0.5, standPos.getY(), standPos.getZ() + 0.5) < 2.0) setState(KNOCK);
        } else {
            getNavigation().moveTo(p, STALK_SPEED);
            if (distanceToSqr(p) < 26 * 26) setState(FLIP);   // not hiding properly: he comes for you
        }
        if (t > 3600) setState(FLIP);
    }

    private void tickKnock(ServerLevel sl, int t) {
        if (vanishAtDawn(sl)) return;
        stopMoving();
        Player p = focus();
        if (doorPos == null || !(sl.getBlockState(doorPos).getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) { setState(FLIP); return; }
        faceTowards(doorPos.getX() + 0.5, doorPos.getZ() + 0.5, 20f);
        if (p == null) { discard(); return; }
        if (t % 20 == 0 && !Shelter.isSheltered(sl, p)) { setState(FLIP); return; }
        if (sl.getBlockState(doorPos).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) { onDoorOpened(p, doorPos); return; }
        int c = t % 150;
        if (c == 10 || c == 24 || c == 38) snd(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 3.0f, 0.6f);
        if (c == 149 && ++knockRounds >= 5) {           // nobody answered: he leaves until tomorrow night
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 20, 0.3, 0.8, 0.3, 0.01);
            discard();
        }
    }

    /** Called by GameEvents when a player right-clicks a door while he is knocking. */
    public void onDoorOpened(Player p, BlockPos door) {
        if (getState() != KNOCK || p == null) return;
        moveTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, getYRot(), 0f);
        faceTowards(p.getX(), p.getZ(), 360f);
        grab(p);
    }

    private void grab(Player p) {
        grabbed = p.getUUID(); grabStage = 0;
        entityData.set(D_FLIPPED, true);
        markHunted(p);
        snd(SoundEvents.ENDERMAN_SCREAM, 2f, 0.5f);
        setState(GRAB);
    }

    private void releaseGrab() { grabbed = null; grabStage = 0; }

    private void tickGrab(ServerLevel sl, int t) {
        Player p = grabbed == null ? null : sl.getPlayerByUUID(grabbed);
        if (p == null || !p.isAlive()) { releaseGrab(); if (huntTarget != null) discard(); else setState(CHASE); return; }
        stopMoving();
        faceTowards(p.getX(), p.getZ(), 40f);
        Vec3 d = Vec3.directionFromRotation(0, getYRot());
        if (p instanceof ServerPlayer sp) sp.connection.teleport(getX() + d.x * 0.95, getY(), getZ() + d.z * 0.95, getYRot() + 180f, 12f);
        p.setDeltaMovement(Vec3.ZERO);
        if (t % 12 == 0) snd(SoundEvents.GENERIC_EAT, 1.2f, 0.55f);
        if (t % 50 == 0) {
            grabStage++;
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.6f, 0.02f, 0.02f), 1.5f), p.getX(), p.getY() + 1.1, p.getZ(), 40, 0.3, 0.4, 0.3, 0.03);
            snd(SoundEvents.PLAYER_HURT, 1.5f, 0.6f);
            p.hurt(sl.damageSources().mobAttack(this), 3f);
            switch (grabStage) {
                case 1 -> { msg(p, "It is eating your right arm..."); p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 6000, 2)); }
                case 2 -> { msg(p, "It is eating your left arm..."); p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 6000, 2)); }
                case 3 -> { msg(p, "It is eating your leg..."); p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6000, 1)); }
                default -> {
                    msg(p, "...");
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6000, 3));
                    p.hurt(sl.damageSources().mobAttack(this), 1000f);
                    releaseGrab();
                    if (!p.isAlive() && huntTarget != null) discard(); else setState(CHASE);
                }
            }
        }
    }

    private void tickRegrow(ServerLevel sl, int t) {
        stopMoving();
        Player p = focus();
        if (p != null) faceTowards(p.getX(), p.getZ(), 30f);
        if (t % 6 == 0) {
            snd(SoundEvents.SLIME_SQUISH, 1.2f, 0.45f);
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.5f, 0.02f, 0.02f), 1.0f), getX(), getY() + 1.2, getZ(), 4, 0.35, 0.5, 0.35, 0.0);
        }
        if (t >= REGROW_TICKS) {
            int idx = getRegrowLimb();
            if (idx >= 0) entityData.set(D_LIMBS, getLimbs() | (1 << idx));
            entityData.set(D_REGROW, -1);
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(HollowHostMod.DOLL.get()));
            snd(SoundEvents.ENDERMAN_STARE, 2f, 0.4f);
            setState(CHASE);
        }
    }

    // ---- helpers ----
    private Player focus() {
        if (huntTarget != null) return level().getPlayerByUUID(huntTarget);
        return level().getNearestPlayer(this, 48);
    }

    private boolean isLookedAtBy(Player p) {
        Vec3 to = getEyePosition().subtract(p.getEyePosition());
        double d = to.length();
        if (d < 0.5) return true;
        return p.getViewVector(1f).dot(to.scale(1.0 / d)) > 0.93 && p.hasLineOfSight(this);
    }

    private void faceTowards(double x, double z, float speed) {
        float want = (float) (Mth.atan2(z - getZ(), x - getX()) * 57.29577951308232) - 90f;
        float y = Mth.approachDegrees(getYRot(), want, speed);
        setYRot(y); yBodyRot = y; yHeadRot = y;
    }

    private void stopMoving() {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        xxa = 0; zza = 0;
    }

    private void snd(SoundEvent s, float vol, float pitch) {
        level().playSound(null, getX(), getY() + 1, getZ(), s, SoundSource.HOSTILE, vol, pitch);
    }

    private void msg(Player p, String s) {
        if (p instanceof ServerPlayer sp) sp.displayClientMessage(Component.literal("\u00a74" + s), true);
    }

    private void markHunted(Entity e) {
        if (e instanceof ServerPlayer sp) sp.getPersistentData().putBoolean(HollowHostMod.TAG_HUNTED, true);
    }

    private boolean vanishAtDawn(ServerLevel sl) {
        if (huntTarget == null || forced) return false;
        long tod = sl.getDayTime() % 24000L;
        if (tod >= 12700L && tod <= 23300L) return false;
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 25, 0.3, 0.9, 0.3, 0.01);
        discard();
        return true;
    }

    // ---- save / load ----
    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("HHState", getState()); t.putBoolean("HHFlipped", isFlipped());
        t.putBoolean("HHForced", forced); t.putFloat("HHSitYaw", sitYaw);
        if (huntTarget != null) t.putUUID("HHHunt", huntTarget);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        int s = t.getInt("HHState");
        if (s == GRAB || s == REGROW) s = CHASE;
        if (s == KNOCK) s = STALK;
        entityData.set(D_STATE, s);
        entityData.set(D_FLIPPED, t.getBoolean("HHFlipped"));
        forced = t.getBoolean("HHForced");
        sitYaw = t.contains("HHSitYaw") ? t.getFloat("HHSitYaw") : 180f;
        if (t.hasUUID("HHHunt")) huntTarget = t.getUUID("HHHunt");
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(HollowHostMod.DOLL.get()));
    }
}
