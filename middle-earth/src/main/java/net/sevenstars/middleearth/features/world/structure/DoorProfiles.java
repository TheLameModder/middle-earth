package net.sevenstars.middleearth.features.world.structure;

import net.minecraft.util.Identifier;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rooms of a jigsaw kit come in one copy per doorway profile, so a room joins only a host whose opening its door fits:
 * the copy of room "rooms/brewery" for a six-wide host is "rooms/brewery_h6", and its room jigsaw is named for the
 * profile, as "longbeards/rooms_h6". Code that knows a room by its template (build projects, store overlays, wall caps)
 * reads a copy as its source through base, and finds the copy that joins a jigsaw through variant.
 */
public final class DoorProfiles {
    private static final Pattern PROFILE = Pattern.compile("^(.+)_(h[246])$");

    private DoorProfiles() {}

    /** the template a doorway copy was made from; any other template is its own base */
    public static Identifier base(Identifier template) {
        Matcher matcher = PROFILE.matcher(template.getPath());
        return matcher.matches() ? Identifier.of(template.getNamespace(), matcher.group(1)) : template;
    }

    /** the doorway profile a copy's template or a room jigsaw's name carries, as "h6" */
    public static Optional<String> profile(Identifier id) {
        Matcher matcher = PROFILE.matcher(id.getPath());
        return matcher.matches() ? Optional.of(matcher.group(2)) : Optional.empty();
    }

    /** the copy of a room that joins a jigsaw of this name: the base itself when the name carries no profile */
    public static Identifier variant(Identifier room, Identifier jigsawName) {
        Identifier base = base(room);
        return profile(jigsawName).map(profile -> Identifier.of(base.getNamespace(), base.getPath() + "_" + profile)).orElse(base);
    }
}
