package com.jarvis.item;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;

public class JarvisGlassesItem extends ArmorItem {
    public JarvisGlassesItem(Settings settings) {
        super(JarvisArmorMaterial.INSTANCE, ArmorItem.Type.HELMET, settings);
    }

    public static boolean isWearing(PlayerEntity player) {
        return player.getEquippedStack(EquipmentSlot.HEAD).getItem() instanceof JarvisGlassesItem;
    }
}
