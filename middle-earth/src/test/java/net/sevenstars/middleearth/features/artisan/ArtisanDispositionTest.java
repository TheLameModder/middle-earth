package net.sevenstars.middleearth.features.artisan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.sevenstars.middleearth.resources.datas.common.DispositionType;
import org.junit.jupiter.api.Test;

/**
 * Which Artisan Table recipes a disposition opens: neutral recipes to everyone, the others only to their own
 * disposition, every recipe in creative; an empty or unknown stored disposition reads as neutral rather than throwing,
 * and a recipe naming an unknown one opens only in creative.
 */
class ArtisanDispositionTest {
    @Test
    void storedNamesParseInAnyCaseAndUnknownOnesAreNull() {
        assertEquals(DispositionType.GOOD, DispositionType.parse("Good"));
        assertEquals(DispositionType.EVIL, DispositionType.parse(" evil "));
        assertNull(DispositionType.parse(""));
        assertNull(DispositionType.parse(null));
        assertNull(DispositionType.parse("orcish"));
    }

    @Test
    void anArtisanWithNoDispositionYetSeesNeutralRecipesOnly() {
        DispositionType none = ArtisanCrafting.ofArtisan("");
        assertEquals(DispositionType.NEUTRAL, none);
        assertEquals(DispositionType.NEUTRAL, ArtisanCrafting.ofArtisan("unknown"));
        assertTrue(ArtisanCrafting.opens("neutral", none));
        assertFalse(ArtisanCrafting.opens("good", none));
        assertFalse(ArtisanCrafting.opens("evil", none));
    }

    @Test
    void eachDispositionOpensItsOwnAndCreativeOpensAll() {
        assertTrue(ArtisanCrafting.opens("good", DispositionType.GOOD));
        assertFalse(ArtisanCrafting.opens("evil", DispositionType.GOOD));
        assertTrue(ArtisanCrafting.opens("evil", null));
        assertFalse(ArtisanCrafting.opens("bogus", DispositionType.GOOD));
        assertTrue(ArtisanCrafting.opens("bogus", null));
    }
}
