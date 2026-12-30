package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.names.NameFilterList;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The English name filter: patterns no settlement or character name may hold, matched as a whole word or anywhere in
 * it, and real words and place names that contain one but are fine.
 */
public final class NameFilterEntries {
    private static final List<String> ALLOWED = List.of(
            "analysis", "analyst", "arsenal", "arsenic", "assassin", "bastard sword", "canal", "clitheroe",
            "cockatoo", "cockatrice", "cockburn", "cockermouth", "cocoon", "coonhound", "cripplegate", "cucumber",
            "cumberland", "cumbria", "cumin", "cumulus", "dickcissel", "dickens", "dickinson", "dykeside",
            "essex", "fukuoka", "grapeshot", "hancock", "japan", "middlesex", "mongoose", "niggard",
            "niggardly", "offa's dyke", "peacock", "penistone", "pissarro", "pussy willow", "raccoon", "retardant",
            "scunthorpe", "sextant", "sexton", "shiitake", "shitake", "shittim", "sussex", "titmice",
            "titmouse");

    private final List<NameFilterList.Blocked> blocked = new ArrayList<>();

    private NameFilterEntries() {}

    public static Map<Identifier, NameFilterList> entries() {
        NameFilterEntries english = new NameFilterEntries();
        english.english();
        return Map.of(MiddleEarth.id("english"), new NameFilterList(List.copyOf(english.blocked), ALLOWED));
    }

    private void english() {
        profanity();
        sexual();
        slurs();
    }

    private void profanity() {
        anywhere("fu+c?k+(?:s|ed|er|ers|ing|in|face|wit|head)?");
        word("fuk|phuck|fck|fcuk");
        anywhere("motherfuck\\w*");
        anywhere("shit+(?:s|ty|e|ed|ing|head|hole|face)?");
        anywhere("bullshit");
        word("crap(?:s|py)?");
        word("ass(?:es)?");
        word("arse(?:s)?");
        anywhere("asshole|arsehole|asshat|asswipe|arsewipe|dumbass|jackass|smartass|badass|kickass");
        anywhere("bitch\\w*");
        word("bastard(?:s)?");
        word("damn(?:it|ed)?|goddamn\\w*");
        anywhere("cunt\\w*");
        word("twat(?:s)?");
        word("prick(?:s)?");
        word("dick(?:s|head|hole|wad)?");
        word("cock(?:s|sucker|head)?");
        anywhere("piss(?:ed|er|ing|es)?");
        anywhere("wank\\w*");
        anywhere("bollock\\w*|bollox");
        word("bugger(?:s|ed)?");
        word("tosser(?:s)?");
        word("douche(?:bag)?(?:s)?");
        word("turd(?:s)?");
        word("slag(?:s)?");
        anywhere("skank\\w*");
        anywhere("whore\\w*");
        anywhere("slut\\w*");
    }

    private void sexual() {
        anywhere("porn\\w*");
        word("sex(?:y|ual)?");
        word("penis(?:es)?");
        word("vagina(?:s)?");
        word("anus");
        word("pussy|pussies");
        word("tits?|titties|tittie");
        word("boobs?|boobies");
        word("clit(?:oris|s)?");
        word("cum(?:shot|s|ming)?");
        anywhere("jizz\\w*");
        anywhere("dildo\\w*");
        anywhere("blowjob\\w*|handjob\\w*");
        anywhere("orgasm\\w*");
        word("erection");
        word("horny");
        word("rap(?:e|es|ed|ing|ist|ists)");
        anywhere("molest\\w*");
        word("pedo(?:phile)?s?|paedo(?:phile)?s?");
        word("incest");
        anywhere("bestiality");
        word("nude(?:s)?|naked");
        word("milf");
        word("anal");
        anywhere("butthole");
    }

    private void slurs() {
        anywhere("nigg(?:a|ah|as|az|er|ers|uh)");
        word("negro(?:es)?");
        word("coons?");
        word("spics?|spick(?:s)?");
        anywhere("wetbacks?");
        word("beaners?");
        word("chinks?");
        word("gooks?");
        word("japs?");
        word("kikes?");
        anywhere("raghead\\w*|towelhead\\w*");
        word("paki(?:s)?");
        word("wops?");
        word("dagos?");
        word("gyppo(?:s)?|gypped");
        word("pikey(?:s)?");
        word("sambo(?:s)?");
        anywhere("jigaboo\\w*");
        anywhere("porch ?monkey\\w*");
        anywhere("golliwog\\w*");
        word("redskins?");
        word("injuns?");
        word("halfbreeds?");
        anywhere("zipperheads?");
        word("chinamen|chinaman");
        word("fag(?:s|got|gots|gy)?");
        anywhere("faggot\\w*");
        word("dykes?");
        word("tranny|trannies");
        word("homos?");
        word("queers?");
        anywhere("shemale\\w*");
        anywhere("retard\\w*");
        word("tards?");
        word("spaz(?:z)?|spastic(?:s)?");
        word("mongs?|mongoloid(?:s)?");
        word("cripples?");
        word("nazi\\w*");
        anywhere("hitler\\w*");
        word("heil");
        word("kkk");
        anywhere("white ?power");
        anywhere("sieg ?heil");
        word("holocaust");
        word("genocide");
    }

    private void word(String pattern) {
        blocked.add(new NameFilterList.Blocked(pattern, NameFilterList.Mode.WORD));
    }

    private void anywhere(String pattern) {
        blocked.add(new NameFilterList.Blocked(pattern, NameFilterList.Mode.ANYWHERE));
    }
}
