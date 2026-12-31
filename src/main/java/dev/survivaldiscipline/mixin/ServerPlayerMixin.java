package dev.survivaldiscipline.mixin;

import dev.survivaldiscipline.SurvivalDiscipline;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "setGameMode", at = @At("RETURN"), require = 1)
    private void survivaldiscipline$onGameModeChanged(
            GameType requestedMode,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!Boolean.TRUE.equals(cir.getReturnValue()) || requestedMode != GameType.CREATIVE) {
            return;
        }

        ServerPlayer player = (ServerPlayer) (Object) this;
        MinecraftServer server = player.level().getServer();
        if (server != null) {
            SurvivalDiscipline.punishCreativeMode(server);
        }
    }
}
