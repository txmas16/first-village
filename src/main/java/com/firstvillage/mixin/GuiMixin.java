package com.firstvillage.mixin;

import com.firstvillage.ClientHandler;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// runs every frame, also while the world is loading
@Mixin(Gui.class)
public class GuiMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void firstvillage$frame(CallbackInfo ci) {
        ClientHandler.onFrame();
    }
}
