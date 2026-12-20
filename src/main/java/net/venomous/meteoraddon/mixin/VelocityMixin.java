package net.venomous.meteoraddon.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;
import net.venomous.meteoraddon.modules.movement.Velocity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

@Mixin(ClientPacketListener.class)
abstract class VelocityMixin {
    // Both expressions run after the vanilla packet handler switches to the client thread.
    @ModifyExpressionValue(method = "handleSetEntityMotion", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundSetEntityMotionPacket;movement()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 venomous$motion(Vec3 motion, ClientboundSetEntityMotionPacket packet) {
        return Velocity.motion(packet.id(), motion);
    }

    @ModifyExpressionValue(method = "handleExplosion", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ClientboundExplodePacket;playerKnockback()Ljava/util/Optional;"))
    private Optional<Vec3> venomous$explosion(Optional<Vec3> impulse) {
        return impulse.map(Velocity::explosion);
    }
}
