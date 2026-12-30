package net.sevenstars.middleearth.features.smithing.client;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;
import net.sevenstars.middleearth.MiddleEarth;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * How a piece sits in tongs out of the inventory (TongsPieceModelRenderer), from resource packs:
 * assets/&lt;namespace&gt;/tongs_holds/&lt;item path&gt;.json names the item by its own path. Pieces without one keep the
 * automatic long-axis grip.
 * <pre>
 * { "grip": [x, y], "far": [x, y], "angle": 0, "roll": 10, "along": 0, "spin": 0, "gui": { "turn": 0, "move": [0, 0] } }
 * </pre>
 * In the piece sprite's pixels (x right, y down): gripped at {@code grip}, the line toward {@code far} turned
 * {@code angle} degrees from the tongs' length (counter-clockwise as the tongs' sprite is drawn), rolled {@code roll}
 * degrees about the tongs' length (90 stands it square to their plane, its faces to the jaws), slid {@code along} pixels
 * out past the jaw tips, and first spun {@code spin} degrees about its own grip-to-far line. The optional {@code gui}
 * block only touches the slot icon: the piece slid {@code move} pixels (x right, y down), then turned {@code turn}
 * degrees clockwise about the jaw tips.
 */
@Environment(EnvType.CLIENT)
public final class TongsHolds {
    private static final String FOLDER = "tongs_holds";
    private static final float ROLL = 10F;
    private static final Map<Item, Hold> HOLDS = new HashMap<>();

    private TongsHolds() {}

    /** A point on the piece sprite, written {@code [x, y]} in its pixels. */
    public record Point(float x, float y) {
        public static final Codec<Point> CODEC = Codec.list(Codec.FLOAT, 2, 2)
            .xmap(xy -> new Point(xy.get(0), xy.get(1)), point -> List.of(point.x, point.y));
        public static final Point ZERO = new Point(0F, 0F);
    }

    /** The slot icon's own nudge: turned {@code turn} degrees, slid {@code move} pixels. */
    public record Gui(float turn, Point move) {
        public static final Codec<Gui> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("turn", 0F).forGetter(Gui::turn),
            Point.CODEC.optionalFieldOf("move", Point.ZERO).forGetter(Gui::move)
        ).apply(i, Gui::new));
        public static final Gui NONE = new Gui(0F, Point.ZERO);
    }

    public record Hold(float gripX, float gripY, float farX, float farY, float angle, float roll, float along, float spin,
                       float guiTurn, float guiMoveX, float guiMoveY) {
        public static final Codec<Hold> CODEC = RecordCodecBuilder.create(i -> i.group(
            Point.CODEC.fieldOf("grip").forGetter(hold -> new Point(hold.gripX, hold.gripY)),
            Point.CODEC.fieldOf("far").forGetter(hold -> new Point(hold.farX, hold.farY)),
            Codec.FLOAT.optionalFieldOf("angle", 0F).forGetter(Hold::angle),
            Codec.FLOAT.optionalFieldOf("roll", ROLL).forGetter(Hold::roll),
            Codec.FLOAT.optionalFieldOf("along", 0F).forGetter(Hold::along),
            Codec.FLOAT.optionalFieldOf("spin", 0F).forGetter(Hold::spin),
            Gui.CODEC.optionalFieldOf("gui", Gui.NONE).forGetter(Hold::gui)
        ).apply(i, (grip, far, angle, roll, along, spin, gui) -> new Hold(grip, far, angle, roll, along, spin, gui)));

        public Hold(Point grip, Point far, float angle, float roll, float along, float spin, Gui gui) {
            this(grip.x(), grip.y(), far.x(), far.y(), angle, roll, along, spin,
                gui.turn(), gui.move().x(), gui.move().y());
        }

        public Gui gui() {
            return new Gui(guiTurn, new Point(guiMoveX, guiMoveY));
        }

        /** The grip-to-far line in the piece's model units (y up), the axis {@code spin} turns about. */
        public Vector3f line() {
            return new Vector3f(farX - gripX, -(farY - gripY), 0F).normalize();
        }

        /** The in-plane turn, in degrees, that lays the grip-to-far line at {@code angle} from the tongs' length. */
        public float turn() {
            // sprite y runs down and the piece is drawn turned about Y, so its grip-to-far line is (-dx, -dy) there
            double now = Math.atan2(-(farY - gripY), -(farX - gripX));
            return (float) Math.toDegrees(Math.toRadians(45 + angle) - now);
        }
    }

    public static @Nullable Hold get(Item item) {
        return HOLDS.get(item);
    }

    public static void register() {
        ResourceLoader.get(ResourceType.CLIENT_RESOURCES).registerReloader(MiddleEarth.id(FOLDER),
            (SynchronousResourceReloader) TongsHolds::load);
    }

    private static void load(ResourceManager manager) {
        HOLDS.clear();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier at = file.getKey();
            String path = at.getPath().substring(FOLDER.length() + 1, at.getPath().length() - ".json".length());
            Identifier itemId = Identifier.of(at.getNamespace(), path);
            if (!Registries.ITEM.containsId(itemId)) {
                MiddleEarth.LOGGER.logError("Tongs hold " + at + " names no item");
                continue;
            }
            try (Reader reader = file.getValue().getReader()) {
                Hold.CODEC.parse(JsonOps.INSTANCE, JsonHelper.deserialize(reader))
                    .ifSuccess(hold -> HOLDS.put(Registries.ITEM.get(itemId), hold))
                    .ifError(error -> MiddleEarth.LOGGER.logError("Could not read tongs hold " + at + ": "
                        + error.message()));
            } catch (IOException | JsonParseException e) {
                MiddleEarth.LOGGER.logError("Could not read tongs hold " + at, e);
            }
        }
    }
}
