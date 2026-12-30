package net.sevenstars.middleearth.datageneration.providers.advancements;

import net.minecraft.advancement.AdvancementDisplay;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.util.Optional;

/**
 * Datagen: the few kinds of advancement display the mod's tabs use, named by how they show, so a content class
 * never passes a row of flags.
 */
public final class AdvancementDisplays {
    private AdvancementDisplays() {
    }

    /** A tab's root: always shown, with the tab's background, and silent when earned. */
    public static AdvancementDisplay root(ItemStack icon, Text title, Text description, Identifier background) {
        return new AdvancementDisplay(icon, title, description, Optional.of(new AssetInfo.TextureAssetInfo(background)),
            AdvancementFrame.TASK, false, false, false);
    }

    /** Hidden until earned, then shown with a toast. */
    public static AdvancementDisplay secret(ItemStack icon, Text title, Text description, AdvancementFrame frame) {
        return new AdvancementDisplay(icon, title, description, Optional.empty(), frame, true, false, true);
    }

    /** Hidden until earned, then shown with a toast and told in chat. */
    public static AdvancementDisplay secretAnnounced(ItemStack icon, Text title, Text description,
                                                     AdvancementFrame frame) {
        return new AdvancementDisplay(icon, title, description, Optional.empty(), frame, true, true, true);
    }

    /** Always shown, with a toast when earned. */
    public static AdvancementDisplay shown(ItemStack icon, Text title, Text description, AdvancementFrame frame) {
        return new AdvancementDisplay(icon, title, description, Optional.empty(), frame, true, false, false);
    }
}
