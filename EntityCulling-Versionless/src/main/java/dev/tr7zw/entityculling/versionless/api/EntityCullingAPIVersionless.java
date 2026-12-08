package dev.tr7zw.entityculling.versionless.api;

import dev.tr7zw.entityculling.versionless.*;
import dev.tr7zw.transition.event.*;
import lombok.*;
import lombok.experimental.*;

@UtilityClass
public final class EntityCullingAPIVersionless {

    /**
     * Event to handle your own custom culling in the Entity Culling pipeline. Gets called from the background cull task,
     * and allows to check the visibility of any AABB via the two corners.
     */
    @Getter
    private final static Event<CullingProvider> CULLING_EVENT = EventFactory.createEvent();

    /**
    * Allows to bypass the culling and tickculling temporarily, for example when rendering a special effect or a cutscene.
    * When set to true, all entities will be rendered/ticked regardless of culling state. The cull task will still be
    * running in the background, so no stale state gets created.
     */
    @Getter
    @Setter
    private static boolean renderBypass = false;

    /**
     * Checks if the Entity Culling mod is enabled.
     */
    public static boolean isEnabled() {
        return EntityCullingVersionlessBase.enabled;
    }

    /**
     * Sets the enabled state of the Entity Culling mod. When set to false, the mod will not perform any culling or
     * tickculling, and the background cull task will be idle. Used to fully turn off the mod without uninstalling it.
     * @param enabled whether the Entity Culling mod should be enabled
     */
    public static void setEnabled(boolean enabled) {
        EntityCullingVersionlessBase.enabled = enabled;
    }

}
