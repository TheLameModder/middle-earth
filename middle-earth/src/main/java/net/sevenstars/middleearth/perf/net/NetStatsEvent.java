package net.sevenstars.middleearth.perf.net;

import jdk.jfr.Category;
import jdk.jfr.DataAmount;
import jdk.jfr.Description;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.Period;

/** A JFR record of each second's outgoing server traffic, from the packet meter (see {@link NetStats}). */
@Name("middleearth.NetStats")
@Label("Middle-earth Packet Meter")
@Category({"Middle-earth", "Network"})
@Description("Server-to-client traffic in the last second, on the wire and before compression")
@Period("1 s")
public class NetStatsEvent extends jdk.jfr.Event {
    @Label("Bytes on the wire")
    @DataAmount
    public long wireBytes;

    @Label("Bytes before compression")
    @DataAmount
    public long rawBytes;

    @Label("Packets")
    public long packets;

    @Label("Flushes")
    public long flushes;

    @Label("Players connected")
    public int players;
}
