package dev.tr7zw.entityculling;

import java.util.*;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;

import dev.tr7zw.entityculling.provider.*;
import dev.tr7zw.entityculling.util.*;
import dev.tr7zw.entityculling.versionless.occlusionculling.OcclusionCullingInstance;

import dev.tr7zw.entityculling.access.*;
import dev.tr7zw.entityculling.versionless.EntityCullingVersionlessBase;
import dev.tr7zw.entityculling.versionless.occlusionculling.cache.*;
import dev.tr7zw.transition.manager.*;
import dev.tr7zw.transition.mc.ClientUtil;
import dev.tr7zw.transition.mc.ComponentProvider;
import dev.tr7zw.transition.mc.GeneralUtil;
import lombok.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

public abstract class EntityCullingModBase extends EntityCullingVersionlessBase {

    public static EntityCullingModBase instance;
    public final DebugCollector debugCollector = new DebugCollector();
    public Set<BlockEntityType<?>> blockEntityWhitelist = new HashSet<>();
    public Set<EntityType<?>> entityWhitelist = new HashSet<>();
    public Set<EntityType<?>> tickCullWhitelists = new HashSet<>();
    public CullTask cullTask;
    private Set<Function<BlockEntity, Boolean>> dynamicBlockEntityWhitelist = new HashSet<>();
    private Set<Function<Entity, Boolean>> dynamicEntityWhitelist = new HashSet<>();
    private int tickCounter = 0;
    public double lastTickTime = 0;
    private boolean freezeCamera = false;
    @Getter
    private AABB disableTickCullingBox = new AABB(0, 0, 0, 1, 1, 1);
    public static volatile long tickTimeMs = System.currentTimeMillis();
    // preallocation sizes, adding a small buffer to hopefully avoid any resizing during runtime
    private static final int PREALLOC_BUFFER = 10;
    private int lastEntityCount = 0;
    private int lastBlockEntityCount = 0;
    //? if >= 1.21.9 {

    public net.minecraft.client.renderer.culling.Frustum frustum = null;
    //? }

    public void onInitialize() {
        instance = this;
        super.onInitialize();
        cache = new OptimisticArrayCache(config.tracingDistance);
        dataProvider = new DirectProvider();
        culling = new OcclusionCullingInstance(config.tracingDistance, dataProvider, cache);
        cullTask = new CullTask(culling, cache, dataProvider);

        cullThread = new Thread(cullTask, "CullThread");
        cullThread.setDaemon(true); // may be parked for up to a second, don't hold up the shutdown
        cullThread.setUncaughtExceptionHandler((thread, ex) -> {
            LOGGER.error("The CullingThread has crashed! Please report the following stacktrace!", ex);
        });

        CodeManager.getInstance().registerCode("entityculling_debug", () -> {
            debugCollector.requestStart();
        });
        CodeManager.getInstance().registerCode("entityculling_freezecam", () -> {
            freezeCamera = !freezeCamera;
            ClientUtil.sendChatMessage(ComponentProvider.literal("Toggle freeze camera: " + freezeCamera));
        });
        initModloader();
    }

    public void worldTick() {
        requestCull();
    }

    private void requestCull() {
        cullTask.requestCull = true;
        LockSupport.unpark(cullThread);
    }

    public void clientTick() {
        tickTimeMs = System.currentTimeMillis();
        // late init
        if (!lateInit) {
            lateInit = true;
            cullThread.start();
            for (String blockId : config.blockEntityWhitelist) {
                Optional<BlockEntityType<?>> block = BuiltInRegistries.BLOCK_ENTITY_TYPE
                        .getOptional(GeneralUtil.getResourceLocation(blockId));
                block.ifPresent(b -> {
                    blockEntityWhitelist.add(b);
                });
            }
            for (String entityType : config.tickCullingWhitelist) {
                Optional<EntityType<?>> entity = BuiltInRegistries.ENTITY_TYPE
                        .getOptional(GeneralUtil.getResourceLocation(entityType));
                entity.ifPresent(e -> {
                    tickCullWhitelists.add(e);
                });
            }
            for (String entityType : config.entityWhitelist) {
                Optional<EntityType<?>> entity = BuiltInRegistries.ENTITY_TYPE
                        .getOptional(GeneralUtil.getResourceLocation(entityType));
                entity.ifPresent(e -> {
                    entityWhitelist.add(e);
                });
            }
        }
        // Handle keybinds
        if (!KeybindHolder.INSTANCE.keybind.isUnbound() && KeybindHolder.INSTANCE.keybind.isDown()) {
            if (pressed)
                return;
            pressed = true;
            enabled = !enabled;
            if (enabled) {
                ClientUtil.sendChatMessage(ComponentProvider.literal("Culling on").withStyle(ChatFormatting.GREEN));
            } else {
                ClientUtil.sendChatMessage(ComponentProvider.literal("Culling off").withStyle(ChatFormatting.RED));
            }
        } else {
            pressed = false;
        }
        if (!KeybindHolder.INSTANCE.keybindBoxes.isUnbound() && KeybindHolder.INSTANCE.keybindBoxes.isDown()) {
            if (pressedBox)
                return;
            pressedBox = true;
            debugHitboxes = !debugHitboxes;
            if (debugHitboxes) {
                ClientUtil.sendChatMessage(
                        ComponentProvider.literal("Debug Cullboxes on").withStyle(ChatFormatting.GREEN));
            } else {
                ClientUtil.sendChatMessage(
                        ComponentProvider.literal("Debug Cullboxes off").withStyle(ChatFormatting.RED));
            }
        } else {
            pressedBox = false;
        }
        // Cull logic preparation
        long start = System.nanoTime();
        debugCollector.tick();
        Minecraft client = Minecraft.getInstance();
        boolean ingame = client.level != null && client.player != null && client.player.tickCount > 10;
        if (ingame && enabled) {
            boolean changed = false;
            if (tickCounter++ % config.captureRate == 0) {
                if (config.safeMode) {
                    extractEntityData(client);
                }
                changed = true;
            }

            cullTask.setIngame(true);
            disableTickCullingBox = client.player.getBoundingBox().inflate(1.5);
            if (!freezeCamera) {
                cullTask.setCameraMC(EntityCullingModBase.instance.config.debugMode ? client.player.getEyePosition(0)
                        : /*? >= 26.2 {*/client.gameRenderer
                                .mainCamera() /*?} else {*/ /*client.gameRenderer.getMainCamera() *//*?}*/
                                /*? >= 1.21.11 {*/.position() /*?} else {*/ /*.getPosition() *//*?}*/);
            }
            requestCull();
            if (changed) {
                lastTickTime = (System.nanoTime() - start) / 1_000_000.0;
            }
        } else {
            cullTask.setIngame(false);
            cullTask.setEntitiesForRendering(Collections.emptyList());
            cullTask.setBlockEntities(Collections.emptyList());
            lastTickTime = (System.nanoTime() - start) / 1_000_000.0;
        }
    }

    void extractEntityData(Minecraft client) {
        if (!config.skipEntityCulling) {
            List<Cullable> entities = new ArrayList<>(lastEntityCount + PREALLOC_BUFFER);
            for (Entity entity : client.level.entitiesForRendering()) {
                Cullable cullable = prefetchEntityData(entity);
                if (cullable != null) {
                    entities.add(cullable);
                }
            }
            lastEntityCount = entities.size();
            cullTask.setEntitiesForRendering(entities);
            debugCollector.getDataHolder().consideredEntities = entities.size();
        }
        if (!config.skipBlockEntityCulling) {
            List<Cullable> blockEntities = new ArrayList<>(lastBlockEntityCount + PREALLOC_BUFFER);
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    //? if >= 26.0 {
                    LevelChunk chunk = client.level.getChunk(client.player.chunkPosition().x() + x,
                            client.player.chunkPosition().z() + z);
                    //? } else {

                    /*LevelChunk chunk = client.level.getChunk(client.player.chunkPosition().x + x,
                            client.player.chunkPosition().z + z);
                    *///? }
                    prefetchBlockEntityData(blockEntities, chunk.getBlockEntities());
                }
            }
            lastBlockEntityCount = blockEntities.size();
            cullTask.setBlockEntities(blockEntities);
            debugCollector.getDataHolder().consideredBlockEntities = blockEntities.size();
        }
    }

    private void prefetchBlockEntityData(List<Cullable> blockEntities, Map<BlockPos, BlockEntity> entities) {
        for (BlockEntity entity : entities.values()) {
            if (entity instanceof Cullable cullable) {
                if (blockEntityWhitelist.contains(entity.getType())
                        || Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(entity) == null) {
                    // No renderer/whitelisted, so no culling
                    continue;
                }
                cullable.setEc$BoundingBox(setupAABB(entity, entity.getBlockPos()));
                cullable.setEc$PBlockPos(entity.getBlockPos());
                blockEntities.add(cullable);
            }
        }
    }

    private Cullable prefetchEntityData(Entity entity) {
        if (entity instanceof Cullable cullable) {
            if (entityWhitelist.contains(entity.getType())) {
                return null;
            }
            cullable.setShouldEntityAppearGlowing(Minecraft.getInstance().shouldEntityAppearGlowing(entity));
            AABB boundingBox = NMSCullingHelper.getCullingBox(entity);
            // The lead is rendered as part of the leashed entity, extending to its holder.
            // Vanilla's frustum culling accounts for this by also testing the holder's box
            // (see EntityRenderer#shouldRender), so mirror that here by expanding the
            // culling box to include the holder. Otherwise holding/leashing an occluded
            // entity makes its lead disappear even where the holder end is visible.
            Entity leashHolder = NMSCullingHelper.getLeashHolder(entity);
            if (boundingBox != null && leashHolder != null) {
                AABB leashHolderBox = NMSCullingHelper.getCullingBox(leashHolder);
                if (leashHolderBox != null) {
                    boundingBox = boundingBox.minmax(leashHolderBox);
                }
            }
            cullable.setEc$BoundingBox(boundingBox);
            cullable.setEc$Position(entity.position());
            cullable.setEc$Velocity(entity.getDeltaMovement());
            return cullable;
        }
        return null;
    }

    public abstract AABB setupAABB(BlockEntity entity, BlockPos pos);

    public boolean isBlockEntityDynamicWhitelisted(Cullable entity) {
        if (dynamicBlockEntityWhitelist.isEmpty()) {
            return false; // skip the iterator allocation
        }
        for (Function<BlockEntity, Boolean> fun : dynamicBlockEntityWhitelist) {
            if (entity instanceof BlockEntity be && fun.apply(be)) {
                return true;
            }
        }
        return false;
    }

    public boolean isEntityDynamicWhitelisted(Cullable entity) {
        if (dynamicEntityWhitelist.isEmpty()) {
            return false; // skip the iterator allocation
        }
        for (Function<Entity, Boolean> fun : dynamicEntityWhitelist) {
            if (entity instanceof Entity ent && fun.apply(ent)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Add a dynamic function that can return true to disable culling for a
     * BlockEntity temporarly.
     * 
     * @param function
     */
    public void addDynamicBlockEntityWhitelist(Function<BlockEntity, Boolean> function) {
        this.dynamicBlockEntityWhitelist.add(function);
    }

    /**
     * Add a dynamic function that can return true to disable culling for an entity
     * temporarly.
     * 
     * @param function
     */
    public void addDynamicEntityWhitelist(Function<Entity, Boolean> function) {
        this.dynamicEntityWhitelist.add(function);
    }

}
