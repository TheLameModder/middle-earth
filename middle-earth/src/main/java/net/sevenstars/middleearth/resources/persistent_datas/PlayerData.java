package net.sevenstars.middleearth.resources.persistent_datas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.Objects;
import java.util.Optional;

/**
 * One player's Middle-earth record: faction, spawn, race, overworld origin and the Delver's-fear counter.
 * Saved and loaded through {@link #CODEC}; every field is optional, so a missing or damaged field falls back to its
 * default instead of losing the record. Mutators return whether anything changed, so the caller marks the saved
 * state dirty only on a real change.
 */
public class PlayerData {
    /** The origin's key from before the save and load keys were made to match; still read so older saves load. */
    private static final String LEGACY_ORIGIN_KEY = "posOrigin";

    public static final Codec<PlayerData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.lenientOptionalFieldOf("faction").forGetter(data -> Optional.ofNullable(data.faction)),
            Identifier.CODEC.lenientOptionalFieldOf("spawn").forGetter(data -> Optional.ofNullable(data.spawn)),
            Identifier.CODEC.lenientOptionalFieldOf("race").forGetter(data -> Optional.ofNullable(data.race)),
            BlockPos.CODEC.lenientOptionalFieldOf("origin_pos").forGetter(data -> Optional.ofNullable(data.posOrigin)),
            BlockPos.CODEC.lenientOptionalFieldOf(LEGACY_ORIGIN_KEY).forGetter(data -> Optional.empty()),
            Identifier.CODEC.lenientOptionalFieldOf("dimensionOrigin").forGetter(data -> Optional.ofNullable(data.dimensionOrigin)),
            Codec.INT.lenientOptionalFieldOf("delversFearCountInSeconds", 0).forGetter(data -> data.delversFearCountInSeconds)
    ).apply(instance, PlayerData::decoded));

    private Identifier faction;
    private Identifier spawn;
    private Identifier race;
    private BlockPos posOrigin;
    private Identifier dimensionOrigin;

    private int delversFearCountInSeconds = 0;

    public PlayerData() {}

    private static PlayerData decoded(Optional<Identifier> faction, Optional<Identifier> spawn, Optional<Identifier> race,
                                      Optional<BlockPos> origin, Optional<BlockPos> legacyOrigin,
                                      Optional<Identifier> dimensionOrigin, int delversFear) {
        PlayerData data = new PlayerData();
        data.faction = faction.orElse(null);
        data.spawn = spawn.orElse(null);
        data.race = race.orElse(null);
        data.posOrigin = origin.or(() -> legacyOrigin).orElse(null);
        data.dimensionOrigin = dimensionOrigin.orElse(null);
        data.delversFearCountInSeconds = delversFear;
        return data;
    }

    public static PlayerData fromNbt(NbtCompound nbt) {
        return CODEC.parse(NbtOps.INSTANCE, nbt)
                .resultOrPartial(error -> MiddleEarth.LOGGER.logError("PlayerData: could not read a player record: " + error))
                .orElseGet(PlayerData::new);
    }

    public NbtCompound toNbt() {
        NbtElement encoded = CODEC.encodeStart(NbtOps.INSTANCE, this)
                .resultOrPartial(error -> MiddleEarth.LOGGER.logError("PlayerData: could not write a player record: " + error))
                .orElse(null);
        return encoded instanceof NbtCompound compound ? compound : new NbtCompound();
    }

    public boolean assignNewFactionInformation(Identifier factionId, Identifier spawnId){
        boolean changed = !Objects.equals(this.faction, factionId) || !Objects.equals(this.spawn, spawnId);
        this.faction = factionId;
        this.spawn = spawnId;
        return changed;
    }

    public boolean assignNewRace(Identifier raceId){
        boolean changed = !Objects.equals(this.race, raceId);
        this.race = raceId;
        return changed;
    }

    public boolean assignNewOrigin(Identifier dimensionOrigin, BlockPos newBlockPos){
        boolean changed = !Objects.equals(this.dimensionOrigin, dimensionOrigin) || !Objects.equals(this.posOrigin, newBlockPos);
        this.dimensionOrigin = dimensionOrigin;
        this.posOrigin = newBlockPos;
        return changed;
    }
    public Identifier getFaction(){
        return this.faction;
    }
    public Identifier getRace(){
        return this.race;
    }
    public Identifier getSpawn(){
        return this.spawn;
    }

    public Identifier getDimensionOrigin(){
        return this.dimensionOrigin;
    }
    public BlockPos getOriginPos(){
        return this.posOrigin;
    }


    public int getDelversFearCountInSeconds(){
        return this.delversFearCountInSeconds;
    }
    public void addToDelversFearCountInSeconds(){
         this.delversFearCountInSeconds += 1;
    }
    /** Whether the counter was above zero. */
    public boolean resetDelversFearCount() {
        boolean changed = this.delversFearCountInSeconds != 0;
        this.delversFearCountInSeconds = 0;
        return changed;
    }

    @Override
    public String toString() {
        return "PlayerData[faction=" + faction + ", spawn=" + spawn + ", race=" + race + ", origin=" + posOrigin
                + " in " + dimensionOrigin + ", delversFear=" + delversFearCountInSeconds + "]";
    }
}
