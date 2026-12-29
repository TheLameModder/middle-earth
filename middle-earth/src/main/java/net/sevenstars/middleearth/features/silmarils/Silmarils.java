package net.sevenstars.middleearth.features.silmarils;

import net.sevenstars.middleearth.common.feature.Feature;

/** The three Silmarils of Fëanor. Creative only: nothing crafts, drops or sells them. */
public class Silmarils implements Feature {
    @Override
    public void register() {
        Feature.load(SilmarilItems.class);
    }
}
