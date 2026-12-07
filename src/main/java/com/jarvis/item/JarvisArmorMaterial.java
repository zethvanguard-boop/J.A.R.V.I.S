package com.jarvis.item;

import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/** Zero-protection, unbreakable "armor" so the glasses can sit in the helmet slot. */
public class JarvisArmorMaterial implements ArmorMaterial {
    public static final JarvisArmorMaterial INSTANCE = new JarvisArmorMaterial();

    @Override
    public int getDurability(ArmorItem.Type type) {
        return 0; // 0 = item does not take damage
    }

    @Override
    public int getProtection(ArmorItem.Type type) {
        return 0;
    }

    @Override
    public int getEnchantability() {
        return 15;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SoundEvents.ITEM_ARMOR_EQUIP_GENERIC;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.EMPTY;
    }

    /** Texture: assets/minecraft/textures/models/armor/jarvis_layer_1.png */
    @Override
    public String getName() {
        return "jarvis";
    }

    @Override
    public float getToughness() {
        return 0.0f;
    }

    @Override
    public float getKnockbackResistance() {
        return 0.0f;
    }
}
