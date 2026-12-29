package net.sevenstars.middleearth.item.dataComponents;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.component.ComponentsAccess;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.tooltip.TooltipAppender;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Uuids;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Who made an Artisan Table piece: the maker's name as it was when the piece was made (a player's or a settlement
 * crafter's), shown in the tooltip, and the maker's id, kept for later uses on the server and never looked up for the
 * tooltip. Pieces stamped before names were kept carry an id alone, and read as a blank stamp.
 */
public record ArtisanDataComponent(String maker, Optional<UUID> makerId) implements TooltipAppender {
    public static final ArtisanDataComponent BLANK = new ArtisanDataComponent("", Optional.empty());

    private static final Codec<ArtisanDataComponent> STAMP = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.optionalFieldOf("maker", "").forGetter(ArtisanDataComponent::maker),
        Uuids.CODEC.optionalFieldOf("maker_id").forGetter(ArtisanDataComponent::makerId)
    ).apply(instance, ArtisanDataComponent::new));

    /** A stamp is written as {@link #STAMP}; a bare id from before names were kept still loads, as a blank stamp. */
    public static final Codec<ArtisanDataComponent> CODEC = Codec.either(Uuids.CODEC, STAMP)
        .xmap(stored -> stored.map(oldId -> BLANK, stamp -> stamp), Either::right);

    public static final PacketCodec<ByteBuf, ArtisanDataComponent> PACKET_CODEC = PacketCodec.tuple(
        PacketCodecs.STRING, ArtisanDataComponent::maker,
        PacketCodecs.optional(Uuids.PACKET_CODEC), ArtisanDataComponent::makerId,
        ArtisanDataComponent::new);

    /** The stamp for a piece made by this player or creature, under its name now. */
    public static ArtisanDataComponent of(Entity maker) {
        return new ArtisanDataComponent(maker.getName().getString(), Optional.of(maker.getUuid()));
    }

    @Override
    public void appendTooltip(Item.TooltipContext context, Consumer<Text> textConsumer, TooltipType type, ComponentsAccess components) {
        if (maker.isBlank()) return;
        textConsumer.accept(Text.translatable("tooltip.%s.artisan".formatted(MiddleEarth.MOD_ID)).append(maker).formatted(Formatting.GRAY));
    }
}
