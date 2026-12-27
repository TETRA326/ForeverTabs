package dev.forevertabs.mixin;

import dev.forevertabs.TabBuilder;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeTabs.class)
public abstract class CreativeModeTabsMixin {
    @Inject(method = "buildAllTabContents", at = @At("TAIL"))
    private static void forevertabs$afterBuildAll(CreativeModeTab.ItemDisplayParameters parameters, CallbackInfo ci) {
        TabBuilder.afterBuildAll(parameters);
    }
}
