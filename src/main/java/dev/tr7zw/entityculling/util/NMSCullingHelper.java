package dev.tr7zw.entityculling.util;

import dev.tr7zw.entityculling.access.EntityRendererInter;
import dev.tr7zw.transition.mc.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class NMSCullingHelper {

    private final static Minecraft MC = Minecraft.getInstance();

    @SuppressWarnings("unchecked")
    public static boolean ignoresCulling(Entity entity) {
        if (entity == GeneralUtil.getPlayer()) {
            return true;
        }
        //? if <= 1.21.1 {

        /*return entity.noCulling;
        *///? } else {
        var renderer = MC.getEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) {
            return true;
        }
        return ((EntityRendererInter<Entity>) renderer).entityCullingIgnoresCulling(entity);
        //? }
    }

    @SuppressWarnings("unchecked")
    public static AABB getCullingBox(Entity entity) {
        if (entity instanceof ArmorStand armorStand && armorStand.isMarker()) {
            // Marker armor stands have no bounding box by default, so we create the default one here
            //? if >= 26.2 {

            return EntityTypes.ARMOR_STAND.getDimensions().makeBoundingBox(entity.position());
            //? } else {

            /*return EntityType.ARMOR_STAND.getDimensions().makeBoundingBox(entity.position());
            *///? }
        }
        //? if <= 1.21.1 {

        /*return entity.getBoundingBoxForCulling();
        *///? } else {
        var renderer = MC.getEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) {
            return null;
        }
        return ((EntityRendererInter<Entity>) renderer).entityCullingGetCullingBox(entity);
        //? }
    }

    public static Entity getLeashHolder(Entity entity) {
        //? if >= 1.21.1 {

        return entity instanceof Leashable leashable ? leashable.getLeashHolder() : null;
        //? } else {

        /*return entity instanceof Mob mob ? mob.getLeashHolder() : null;
        *///? }
    }

    public static Vec3 getRenderOffset(EntityRenderer entityRenderer, Entity entity, float tickDelta) {
        //? if <= 1.21.1 {

        /*return entityRenderer.getRenderOffset(entity, tickDelta);
        *///? } else {

        return entityRenderer.getRenderOffset(entityRenderer.createRenderState(entity, tickDelta));
        //? }
    }

}
