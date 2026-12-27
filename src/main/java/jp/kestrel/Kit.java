package jp.kestrel;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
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
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.joml.Matrix4f;

final class Kit {
    static final Key MODEL = Key.key("kestrel:k9");
    private Kit() {}

    static ItemStack gun() {
        // Only a light item can select the invisible zero-light input block.
        var result = ItemStack.of(Material.LIGHT);
        var lightOnly = BlockPredicate.predicate()
                .blocks(RegistrySet.keySet(RegistryKey.BLOCK, BlockTypeKeys.LIGHT)).build();
        result.setData(DataComponentTypes.CAN_BREAK, ItemAdventurePredicate.itemAdventurePredicate()
                .addPredicate(lightOnly).build());
        result.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.CAN_BREAK,DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        // Keep the vanilla attack cooldown from dipping the entire first-person model.
        // The gun's own three-tick cadence is enforced independently in Shooter.
        result.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.ATTACK_SPEED,new AttributeModifier(new NamespacedKey("kestrel","steady"),
                        36,AttributeModifier.Operation.ADD_NUMBER),EquipmentSlotGroup.MAINHAND).build());
        result.setData(DataComponentTypes.ITEM_MODEL, MODEL);
        result.setData(DataComponentTypes.ITEM_NAME, Component.text("K-9    /    KESTREL",
            TextColor.color(0x64ead4)).decoration(TextDecoration.ITALIC, false));
        // Keep the item passive. A continuous vanilla use action suppresses left clicks.
        result.setData(DataComponentTypes.SWING_ANIMATION,
            SwingAnimation.swingAnimation().type(SwingAnimation.Animation.NONE).duration(1).build());
        setPose(result, 0);
        return result;
    }

    static boolean isGun(ItemStack stack) {
        return stack != null && (stack.getType() == Material.LIGHT || stack.getType() == Material.FLINT)
                && MODEL.equals(stack.getData(DataComponentTypes.ITEM_MODEL));
    }

    static void setPose(ItemStack item, int pose) {
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(pose).build());
    }

    static ItemDisplay exhibit(Location center) {
        return center.getWorld().spawn(center, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(gun());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformationMatrix(new Matrix4f().scale(1.28f));
        });
    }
}
