package net.sevenstars.middleearth.features.world;

import net.sevenstars.middleearth.common.feature.ClientFeature;
import net.sevenstars.middleearth.features.world.fellowship.client.FellowshipClient;
import net.sevenstars.middleearth.features.world.standing.client.StandingClient;

/** The World Update's client side: so far the fellowship screen, panel and sync, and your own standing tiers. */
public class WorldUpdateClient implements ClientFeature {
    @Override
    public void registerClient() {
        FellowshipClient.register();
        StandingClient.register();
    }
}
