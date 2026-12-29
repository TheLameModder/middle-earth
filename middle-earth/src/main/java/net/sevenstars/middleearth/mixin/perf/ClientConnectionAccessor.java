package net.sevenstars.middleearth.mixin.perf;

import io.netty.channel.Channel;
import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// The connection's Netty channel, so the packet meter can name a channel after its player
@Mixin(ClientConnection.class)
public interface ClientConnectionAccessor {
    @Accessor("channel")
    Channel middleearth$channel();
}
