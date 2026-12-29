package net.sevenstars.middleearth.mixin.perf;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.handler.EncoderHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.state.NetworkState;
import net.sevenstars.middleearth.perf.net.NetStats;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The packet meter's count of each server-to-client packet as it is encoded; applied only with -Dmiddleearth.netStats=true
@Mixin(EncoderHandler.class)
public abstract class NetStatsEncoderMixin {
    @Shadow
    @Final
    private NetworkState<?> state;

    @Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/packet/Packet;Lio/netty/buffer/ByteBuf;)V", at = @At("RETURN"))
    private void middleearth$count(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf out, CallbackInfo ci) {
        if (state.side() == NetworkSide.CLIENTBOUND) NetStats.encoded(ctx.channel(), packet, out.readableBytes());
    }
}
