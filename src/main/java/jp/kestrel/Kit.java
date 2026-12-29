package jp.kestrel;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.ItemAdventurePredicate;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.block.BlockPredicate;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.BlockTypeKeys;
import io.papermc.paper.registry.set.RegistrySet;
import io.papermc.paper.datacomponent.item.SwingAnimation;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.joml.Matrix4f;

final class Kit {
    private static final Key LEGACY = Key.key("kestrel:k9");
    private Kit() {}

    static ItemStack gun(Weapon weapon, boolean packReady) {
        // Only a light item can select the invisible zero-light input block.
        var result = ItemStack.of(Material.LIGHT);
        var lightOnly = BlockPredicate.predicate()
                .blocks(RegistrySet.keySet(RegistryKey.BLOCK, BlockTypeKeys.LIGHT)).build();
        result.setData(DataComponentTypes.CAN_BREAK, ItemAdventurePredicate.itemAdventurePredicate()
                .addPredicate(lightOnly).build());
        result.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.CAN_BREAK,DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        // Keep the vanilla attack cooldown from dipping the entire first-person model.
        // Each gun's own cadence is enforced independently in Shooter.
        result.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.ATTACK_SPEED,new AttributeModifier(new NamespacedKey("kestrel","steady"),
                        36,AttributeModifier.Operation.ADD_NUMBER),EquipmentSlotGroup.MAINHAND).build());
        result.setData(DataComponentTypes.ITEM_MODEL, weapon.model);
        result.setData(DataComponentTypes.ITEM_NAME, Component.text(weapon.category+"    /    "+weapon,
            TextColor.color(0x64ead4)).decoration(TextDecoration.ITALIC, false));
        // Keep the item passive. A continuous vanilla use action suppresses left clicks.
        result.setData(DataComponentTypes.SWING_ANIMATION,
            SwingAnimation.swingAnimation().type(SwingAnimation.Animation.NONE).duration(1).build());
        setPose(result, weapon, 0, packReady);
        return result;
    }

    // During a range reset, also clear retired IDs from an older catalog.
    static boolean isRangeItem(ItemStack stack) {
        if (isGun(stack)) return true;
        if (stack==null || stack.getType()!=Material.LIGHT) return false;
        Key key=stack.getData(DataComponentTypes.ITEM_MODEL);
        return key!=null && key.namespace().equals("kestrel") && stack.hasData(DataComponentTypes.CUSTOM_MODEL_DATA);
    }

    static boolean isGun(ItemStack stack) {
        if (stack==null || (stack.getType()!=Material.LIGHT && stack.getType()!=Material.FLINT)) return false;
        Key model=stack.getData(DataComponentTypes.ITEM_MODEL);
        if (LEGACY.equals(model)) return true;
        for (Weapon w:Weapon.ALL) if (w.model.equals(model)) return true;
        return false;
    }

    static final int WORKBENCH=120, PHONE=121;

    static ItemStack phone() {
        var item=ItemStack.of(Material.PAPER);
        item.setData(DataComponentTypes.ITEM_MODEL,Key.key("kestrel:phone_hand"));
        item.setData(DataComponentTypes.ITEM_NAME,Component.text("REDLINE RUN  /  スマホ"));
        item.setData(DataComponentTypes.SWING_ANIMATION,
                SwingAnimation.swingAnimation().type(SwingAnimation.Animation.NONE).duration(1).build());
        phoneUse(item);
        return item;
    }

    static boolean isPhone(ItemStack item) {
        return item!=null && item.getType()==Material.PAPER &&
                Key.key("kestrel:phone_hand").equals(item.getData(DataComponentTypes.ITEM_MODEL));
    }

    private static void phoneUse(ItemStack item) {
        item.setData(DataComponentTypes.CONSUMABLE,Consumable.consumable().consumeSeconds(3600)
                .animation(ItemUseAnimation.NONE).hasConsumeParticles(false)
                .sound(Key.key("minecraft:intentionally_empty")).build());
        item.setData(DataComponentTypes.USE_EFFECTS,UseEffects.useEffects()
                .canSprint(true).speedMultiplier(1).interactVibrations(false).build());
    }

    static void setParts(ItemStack item,java.util.Map<Loadout.Part,Loadout.Attachment> parts) {
        var current=item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        var data=CustomModelData.customModelData();
        if (current!=null) data.addFloats(current.floats());
        if (!parts.isEmpty()) for (var part:Loadout.Part.values()) data.addFlag(parts.containsKey(part));
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA,data.build());
    }

    static void setPose(ItemStack item, Weapon weapon, int pose, boolean packReady) {
        var current=item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        var data=CustomModelData.customModelData().addFloat(pose);
        if (current!=null) data.addFlags(current.flags());
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA,data.build());
        // A silent, non-animating use action gives the phone a real button-up packet.
        if (pose==PHONE) {
            phoneUse(item);
        } else if (item.hasData(DataComponentTypes.CONSUMABLE)) {
            item.unsetData(DataComponentTypes.CONSUMABLE);
            item.resetData(DataComponentTypes.USE_EFFECTS);
        }
        // First-person camera overlays are drawn in screen space after the
        // hand pass. No player motion, item transform or view bob enters here.
        if (!packReady || pose==WORKBENCH || pose==PHONE || (pose>=10 && pose<96)) {
            item.unsetData(DataComponentTypes.EQUIPPABLE);
            return;
        }
        boolean ads=pose==1 || (pose>=4 && (pose&1)==1);
        String sight=ads ? (weapon.spec.scope()?"scope":"ads") : weapon.model.value();
        Key overlay=Key.key("kestrel","reticle/"+sight);
        var previous=item.getData(DataComponentTypes.EQUIPPABLE);
        if (previous!=null && overlay.equals(previous.cameraOverlay())) return;
        item.setData(DataComponentTypes.EQUIPPABLE,Equippable.equippable(EquipmentSlot.HAND)
                .cameraOverlay(overlay).equipSound(Key.key("minecraft:intentionally_empty"))
                .swappable(false).dispensable(false).damageOnHurt(false).build());
    }

    static ItemDisplay exhibit(Location center) {
        return center.getWorld().spawn(center, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(gun(Weapon.at(0),false));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformationMatrix(new Matrix4f().scale(1.28f));
        });
    }
}
