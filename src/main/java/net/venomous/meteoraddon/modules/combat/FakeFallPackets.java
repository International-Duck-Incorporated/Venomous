package net.venomous.meteoraddon.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.Vec3;

// spoofs fall distance for the mace smash: one position packet up, one back down. the server books
// the fall from the descent, so the attack right after lands with smash damage while the client
// never left the ground
final class FakeFallPackets {
    private FakeFallPackets() {
    }

    public static void sendFakeFall(LocalPlayer player, double height) {
        if (player == null || player.connection == null) return;

        Vec3 pos = player.position();
        boolean collided = player.horizontalCollision;
        player.connection.send(new ServerboundMovePlayerPacket.Pos(pos.x, pos.y + height, pos.z, false, collided));
        player.connection.send(new ServerboundMovePlayerPacket.Pos(pos.x, pos.y, pos.z, false, collided));
    }
}
