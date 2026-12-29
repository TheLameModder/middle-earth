package net.sevenstars.middleearth.client.settings;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

/** One client frame, for Flight Recorder captures: the frame time, what the Target FPS governor was doing,
 * and where the frame was drawn (FrameContext), so separate play sessions can be compared in like situations. */
@Name("middleearth.Frame")
@Label("Middle-earth Frame")
@Category({"Middle-earth", "Client"})
@Description("Time between the starts of two client frames")
@StackTrace(false)
public class FrameEvent extends jdk.jfr.Event {
    @Label("Frame (ns)")
    public long frameNs;
    @Label("Target FPS")
    public int target;
    @Label("Governor Step")
    public int step;
    @Label("Biome")
    public String biome;
    @Label("Render Distance")
    public int renderDistance;
    @Label("Entities Loaded")
    public int entities;
    @Label("Motion (0 still, 1 walking, 2 fast)")
    public byte motion;
    @Label("Height Above Ground")
    public int aboveGround;
    @Label("Sodium")
    public boolean sodium;
    @Label("Section Uploads")
    public int sectionUploads;
    @Label("Section Upload Bytes")
    public long sectionUploadBytes;
    @Label("Section Upload Time (ns)")
    public long sectionUploadNs;
    @Label("Far Tile Uploads")
    public int farUploads;
    @Label("Far Tile Upload Bytes")
    public long farUploadBytes;
    @Label("Rebuilds Queued or Running")
    public int rebuildsInFlight;
    @Label("Render Thread Allocated Bytes (-1 unknown)")
    public long allocatedBytes;
    @Label("Allocated in Our Draw Passes (-1 unknown)")
    public long ownDrawAllocatedBytes;
    @Label("GC Collections Ended")
    public int gcCount;
    @Label("GC Pause (us)")
    public long gcPauseUs;
    @Label("GC Cause")
    public String gcCause;
    @Label("Terrain Draw Calls")
    public int terrainDrawCalls;
    @Label("Terrain Section Layers Drawn")
    public int terrainSectionLayers;
    @Label("Sections Hidden by Hi-Z")
    public int hiZSections;
    @Label("Entities Hidden by Hi-Z")
    public int hiZEntities;
    @Label("Block Entities Hidden by Hi-Z")
    public int hiZBlockEntities;
    @Label("Entities Culled Behind Terrain")
    public int entitiesCulled;
}
