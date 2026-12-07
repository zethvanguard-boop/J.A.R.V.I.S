package com.jarvis;

import com.jarvis.item.JarvisGlassesItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public class JarvisMod implements ModInitializer {
    public static final String MOD_ID = "jarvis";

    public static final Item JARVIS_GLASSES = Registry.register(
            Registries.ITEM,
            new Identifier(MOD_ID, "jarvis_glasses"),
            new JarvisGlassesItem(new Item.Settings().maxCount(1))
    );

    /** "At your service, sir. All systems are online..." (assets/jarvis/sounds/jarvis_online.ogg) */
    public static final SoundEvent JARVIS_ONLINE_SOUND = registerSound("jarvis_online");

    /** "Initiating perimeter scan, sir..." (assets/jarvis/sounds/jarvis_scan.ogg) */
    public static final SoundEvent JARVIS_SCAN_SOUND = registerSound("jarvis_scan");

    private static SoundEvent registerSound(String name) {
        Identifier id = new Identifier(MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    @Override
    public void onInitialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(JARVIS_GLASSES));
    }
}
