package net.venomous.meteoraddon.mixin;

import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.phys.Vec2;
import net.venomous.meteoraddon.modules.movement.Bridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class BridgeInputMixin extends ClientInput {
    // Change only this tick's input. Minecraft retains ownership of the physical key and toggle state.
    @Inject(method = "tick", at = @At("TAIL"))
    private void venomous$edgeCrouch(CallbackInfo ci) {
        var modules = Modules.get();
        if (modules == null) return;
        Bridge bridge = modules.get(Bridge.class);
        if (bridge == null || !bridge.isActive()) return;
        var physical = keyPresses;
        keyPresses = bridge.guardInput(physical);
        if (physical.left() != keyPresses.left() || physical.right() != keyPresses.right()) {
            // KeyboardInput built the movement vector before this hook added the strafe.
            moveVector = new Vec2(keyPresses.left() ? 1 : -1, -1).normalized();
        }
        float speed = bridge.backingSpeed(keyPresses);
        if (speed != 1) moveVector = moveVector.scale(speed);
    }
}
