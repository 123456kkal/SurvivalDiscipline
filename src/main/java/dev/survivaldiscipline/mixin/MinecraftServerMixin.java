package dev.survivaldiscipline.mixin;

import dev.survivaldiscipline.SurvivalDiscipline;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "loadLevel", at = @At("RETURN"), require = 1)
    private void survivaldiscipline$captureInitialWorldMode(CallbackInfo ci) {
        SurvivalDiscipline.captureInitialWorldMode((MinecraftServer) (Object) this);
    }

    @Inject(method = "runServer", at = @At("RETURN"), require = 1)
    private void survivaldiscipline$deleteWorldAfterShutdown(CallbackInfo ci) {
        SurvivalDiscipline.deleteFlaggedWorldAfterShutdown((MinecraftServer) (Object) this);
    }
}
