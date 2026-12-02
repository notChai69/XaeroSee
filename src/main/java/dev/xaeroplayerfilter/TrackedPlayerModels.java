package dev.xaeroplayerfilter;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import xaero.hud.minimap.player.tracker.PlayerTrackerMinimapElement;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TrackedPlayerModels {
    private static final int VIEW_SIDES = FrustumIntersection.PLANE_MASK_NX | FrustumIntersection.PLANE_MASK_PX
        | FrustumIntersection.PLANE_MASK_NY | FrustumIntersection.PLANE_MASK_PY;
    private static final EquipmentSlot[] DISPLAY_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };
    private static final PlayerModelPart[] SKIN_PARTS = PlayerModelPart.values();
    private static final int ALL_SKIN_PARTS = (1 << SKIN_PARTS.length) - 1;
    private static final Map<UUID, Appearance> appearances = new HashMap<>();
    private static final Map<UUID, Track> tracks = new HashMap<>();
    private static ClientLevel level;
    private static long tick;
    private static int nextRenderId = -1;

    private TrackedPlayerModels() {}

    static void tick(Minecraft client) {
        if (level != client.level) {
            level = client.level;
            appearances.clear();
            tracks.clear();
            tick = 0;
            nextRenderId = -1;
        }
        var connection = client.getConnection();
        if (level == null || connection == null || client.player == null) {
            return;
        }
        tick++;
        UUID self = client.player.getUUID();
        for (AbstractClientPlayer player : level.players()) {
            if (!self.equals(player.getUUID()) && !player.isRemoved()) {
                appearances.computeIfAbsent(player.getUUID(), ignored -> new Appearance()).update(player);
            }
        }

        if (canRender()) {
            tracks.values().removeIf(track -> tick - track.seen > 3);
        } else {
            tracks.clear();
        }

        if (tick % 20 == 0) {
            appearances.entrySet().removeIf(entry -> entry.getValue().seen != tick
                && !tracks.containsKey(entry.getKey()) && connection.getPlayerInfo(entry.getKey()) == null);
        }
    }

    public static void markWorldMarker(PlayerTrackerMinimapElement<?> marker) {
        var client = Minecraft.getInstance();
        if (!canRender() || level == null || level != client.level || client.player == null
            || !level.dimension().equals(marker.getDimension())) {
            return;
        }
        UUID id = marker.getPlayerId();
        if (id == null || id.equals(client.player.getUUID())) {
            return;
        }
        Track track = tracks.get(id);
        if (track != null && track.seen == tick) {
            return;
        }
        double x = marker.getX();
        double y = marker.getY();
        double z = marker.getZ();
        if (!(Math.abs(x) <= 30_000_000 && Math.abs(y) <= 30_000_000 && Math.abs(z) <= 30_000_000)) {
            return;
        }
        if (track == null) {
            var previous = appearances.get(id);
            tracks.put(id, new Track(new Vec3(x, y, z), previous == null ? 0 : previous.yaw));
        } else {
            track.update(x, y, z);
        }
    }

    public static boolean hasVisibleAvatar(UUID id) {
        Track track = tracks.get(id);
        return canRender() && track != null && track.extractedTick == tick;
    }

    public static void extract(float partialTick, LevelRenderState renderState) {
        var distantAvatars = ((DistantAvatarStates) renderState).xaerosee$distantAvatars();
        distantAvatars.clear();
        var client = Minecraft.getInstance();
        if (level == null || level != client.level || tracks.isEmpty() || !canRender()) {
            return;
        }
        var connection = client.getConnection();
        if (connection == null) {
            return;
        }
        var dispatcher = client.getEntityRenderDispatcher();
        var camera = renderState.cameraRenderState;
        var frustum = new FrustumIntersection(new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix));
        float chunkDistance = client.options.getEffectiveRenderDistance() * 16;
        // Voxy can extend the fog and projection independently of the server's chunk distance.
        float distantStart = Math.max(4, Math.min(chunkDistance,
            Math.min(camera.depthFar, camera.fogData.renderDistanceStart)));
        double distantStartSqr = Mth.square(distantStart);
        double fogEndSqr = Mth.square(camera.fogData.renderDistanceEnd);
        int vanillaCount = renderState.entityRenderStates.size();
        double frame = tick + partialTick;
        for (var entry : tracks.entrySet()) {
            UUID id = entry.getKey();
            Track track = entry.getValue();
            track.extractedTick = Long.MIN_VALUE;
            Vec3 position = track.position(frame);
            double distanceSqr = position.distanceToSqr(camera.pos);
            if (level.getEntity(id) instanceof AbstractClientPlayer player && !player.isRemoved()
                && (distanceSqr <= distantStartSqr
                    || (distanceSqr < fogEndSqr && hasVanillaAvatar(renderState, vanillaCount, player.getId())))) {
                track.avatar = null;
                continue;
            }
            float x = (float) (position.x - camera.pos.x);
            float y = (float) (position.y - camera.pos.y);
            float z = (float) (position.z - camera.pos.z);
            // Side planes retain the camera's zoom while accepting targets beyond the chunk far plane.
            if (frustum.intersectAab(x - 0.6f, y, z - 0.6f, x + 0.6f, y + 2, z + 0.6f, VIEW_SIDES) >= 0) {
                continue;
            }
            Appearance appearance = appearances.get(id);
            if (appearance != null && appearance.hidden) {
                continue;
            }
            var info = connection.getPlayerInfo(id);
            if (info == null || info.getGameMode() == GameType.SPECTATOR) {
                continue;
            }
            GameProfile profile = info.getProfile();
            if (!PlayerFilters.allowsWorldName(profile.name())) {
                continue;
            }
            int revision = appearance == null ? 0 : appearance.revision;
            if (track.avatar == null || track.avatar.appearanceRevision != revision) {
                track.avatar = new RenderAvatar(level, profile, appearance, track.renderId);
            }
            track.avatar.setPos(position);
            track.avatar.setOldPosAndRot();
            AvatarRenderState state = (AvatarRenderState) dispatcher.extractEntity(track.avatar, 1.0f);
            state.isInvisible = false;
            state.isInvisibleToPlayer = false;
            state.nameTag = null;
            state.scoreText = null;
            state.shadowRadius = 0;
            state.shadowPieces.clear();
            state.bodyRot = track.yaw(frame);
            state.yRot = 0;
            state.xRot = 0;
            state.walkAnimationPos = track.walkPosition(frame);
            state.walkAnimationSpeed = frame < track.sampleTick + track.duration ? track.walkSpeed : 0;
            state.ageInTicks = (float) frame;
            track.extractedTick = tick;
            if (distanceSqr > distantStartSqr) {
                state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
                distantAvatars.add(state);
            } else {
                renderState.entityRenderStates.add(state);
            }
        }
    }

    private static boolean hasVanillaAvatar(LevelRenderState renderState, int count, int id) {
        for (int index = 0; index < count; index++) {
            if (renderState.entityRenderStates.get(index) instanceof AvatarRenderState avatar && avatar.id == id) {
                return true;
            }
        }
        return false;
    }

    private static boolean canRender() {
        return PlayerFilters.distantModels() && PlayerFilters.mode(PlayerFilters.Surface.WORLD) != PlayerFilters.Mode.OFF;
    }

    private static final class Appearance {
        private final Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        private HumanoidArm mainArm;
        private int skinParts;
        private int revision;
        private boolean hidden;
        private float yaw;
        private long seen;

        private void update(AbstractClientPlayer player) {
            seen = tick;
            hidden = player.isInvisible() || player.isSpectator() || !player.isAlive();
            yaw = player.yBodyRot;
            HumanoidArm arm = player.getMainArm();
            int parts = 0;
            for (PlayerModelPart part : SKIN_PARTS) {
                if (player.isModelPartShown(part)) {
                    parts |= part.getMask();
                }
            }
            if (mainArm != arm || skinParts != parts) {
                mainArm = arm;
                skinParts = parts;
                revision++;
            }
            for (EquipmentSlot slot : DISPLAY_SLOTS) {
                ItemStack current = player.getItemBySlot(slot);
                if (!ItemStack.matches(current, items.getOrDefault(slot, ItemStack.EMPTY))) {
                    items.put(slot, current.copy());
                    revision++;
                }
            }
        }
    }

    // The vanilla renderer handles skins, armor and held items. This proxy never joins the level.
    private static final class RenderAvatar extends RemotePlayer {
        private final int skinParts;
        private final int appearanceRevision;

        private RenderAvatar(ClientLevel level, GameProfile profile, Appearance appearance, int renderId) {
            super(level, profile);
            setId(renderId);
            skinParts = appearance == null ? ALL_SKIN_PARTS : appearance.skinParts;
            appearanceRevision = appearance == null ? 0 : appearance.revision;
            if (appearance != null) {
                setMainArm(appearance.mainArm);
                appearance.items.forEach(equipment::set);
            }
        }

        @Override
        public boolean isModelPartShown(PlayerModelPart part) {
            return (skinParts & part.getMask()) != 0;
        }
    }

    private static final class Track {
        private final int renderId = nextRenderId--;
        private Vec3 from;
        private Vec3 target;
        private float fromYaw;
        private float targetYaw;
        private float fromWalk;
        private float walkDistance;
        private float walkSpeed;
        private long sampleTick = tick;
        private long seen = tick;
        private long extractedTick = Long.MIN_VALUE;
        private int duration = 1;
        private RenderAvatar avatar;

        private Track(Vec3 position, float yaw) {
            from = target = position;
            fromYaw = targetYaw = yaw;
        }

        private void update(double x, double y, double z) {
            seen = tick;
            if (target.x == x && target.y == y && target.z == z) {
                return;
            }
            double dx = x - target.x;
            double dy = y - target.y;
            double dz = z - target.z;
            double horizontal = Math.hypot(dx, dz);
            int interval = (int) Math.clamp(tick - sampleTick, 1, 20);
            boolean teleport = Math.hypot(horizontal, dy) > 4 * interval + 8;
            from = position(tick);
            fromYaw = yaw(tick);
            fromWalk = walkPosition(tick);
            target = new Vec3(x, y, z);
            sampleTick = tick;
            duration = interval;
            if (teleport) {
                from = target;
                walkDistance = walkSpeed = 0;
                return;
            }
            if (horizontal > 0.005) {
                targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            }
            walkDistance = (float) Math.hypot(x - from.x, z - from.z) * 4;
            walkSpeed = Math.min(1, walkDistance / interval);
        }

        private float progress(double frame) {
            return (float) Math.clamp((frame - sampleTick) / duration, 0, 1);
        }

        private Vec3 position(double frame) {
            return frame >= sampleTick + duration || from == target ? target : from.lerp(target, progress(frame));
        }

        private float yaw(double frame) {
            return Mth.rotLerp(progress(frame), fromYaw, targetYaw);
        }

        private float walkPosition(double frame) {
            return fromWalk + walkDistance * progress(frame);
        }
    }
}
