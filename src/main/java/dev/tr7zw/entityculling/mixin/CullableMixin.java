package dev.tr7zw.entityculling.mixin;

import dev.tr7zw.entityculling.versionless.api.*;
import lombok.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import org.spongepowered.asm.mixin.Mixin;

import dev.tr7zw.entityculling.EntityCullingModBase;
import dev.tr7zw.entityculling.versionless.EntityCullingVersionlessBase;
import dev.tr7zw.entityculling.access.Cullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(value = { Entity.class, BlockEntity.class })
public class CullableMixin implements Cullable {

    private long lasttime = 0;
    private boolean culled = false;
    private boolean outOfCamera = false;
    @Getter
    @Setter
    private boolean shouldEntityAppearGlowing = false;
    @Getter
    @Setter
    private AABB ec$BoundingBox = null;
    @Getter
    @Setter
    private Vec3 ec$Position;
    @Getter
    @Setter
    private BlockPos ec$PBlockPos;
    @Getter
    @Setter
    private Vec3 ec$Velocity;

    @Override
    public void setTimeout() {
        lasttime = EntityCullingModBase.tickTimeMs + 1000;
    }

    @Override
    public boolean isForcedVisible() {
        return lasttime > EntityCullingModBase.tickTimeMs;
    }

    @Override
    public void setCulled(boolean value) {
        this.culled = value;
        if (!value) {
            setTimeout();
        }
    }

    @Override
    public boolean isCulled() {
        if (!EntityCullingVersionlessBase.enabled || EntityCullingAPIVersionless.isRenderBypass())
            return false;
        return culled;
    }

    @Override
    public void setOutOfCamera(boolean value) {
        this.outOfCamera = value;
    }

    @Override
    public boolean isOutOfCamera() {
        if (!EntityCullingVersionlessBase.enabled || EntityCullingAPIVersionless.isRenderBypass())
            return false;
        return outOfCamera;
    }

}
