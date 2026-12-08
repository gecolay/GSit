package dev.geco.gsit.mcv.legacy.event;

import dev.geco.gsit.GSitMain;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.spigotmc.event.entity.EntityDismountEvent;
import org.spigotmc.event.entity.EntityMountEvent;

@SuppressWarnings("deprecation")
public class SpigotMountEventHandler implements Listener {

    private final GSitMain gSitMain;

    public SpigotMountEventHandler(GSitMain gSitMain) {
        this.gSitMain = gSitMain;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void entityMountEventLow(EntityMountEvent event) { gSitMain.getEntityEventHandler().handleEntityMountEventLow(event, event.getEntity(), event.getMount()); }

    @EventHandler(priority = EventPriority.HIGH)
    public void entityMountEventHigh(EntityMountEvent event) { gSitMain.getEntityEventHandler().handleEntityMountEventHigh(event, event.getEntity(), event.getMount()); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void entityDismountEvent(EntityDismountEvent event) { gSitMain.getEntityEventHandler().handleEntityDismountEvent(event, event.getEntity(), event.getDismounted()); }

}
