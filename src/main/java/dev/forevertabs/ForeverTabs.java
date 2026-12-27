package dev.forevertabs;

import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(value = ForeverTabs.MODID, dist = Dist.CLIENT)
public final class ForeverTabs {
    public static final String MODID = "forevertabs";
    public static final Logger LOG = LogUtils.getLogger();
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    /** Our tab ids (forevertabs:<id>) mapped to the config tab id. */
    public static final Map<ResourceLocation, String> OUR_TABS = new LinkedHashMap<>();

    public ForeverTabs(IEventBus modBus) {
        TabConfig.load();
        ResourceKey<CreativeModeTab> previous = CreativeModeTabs.SPAWN_EGGS;
        for (TabConfig.Tab t : TabConfig.get().tabs) {
            if (t.id == null || t.id.isBlank()) continue;
            final String tabId = TabConfig.sanitize(t.id);
            final String title = t.title == null ? tabId : t.title;
            final String icon = t.icon;
            final ResourceKey<CreativeModeTab> before = previous;
            TABS.register(tabId, () -> CreativeModeTab.builder()
                    .title(Component.literal(title))
                    .icon(() -> TabBuilder.stackOf(icon))
                    .withTabsBefore(before)
                    .displayItems((params, output) -> {})
                    .build());
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(MODID, tabId);
            OUR_TABS.put(rl, tabId);
            previous = ResourceKey.create(Registries.CREATIVE_MODE_TAB, rl);
        }
        TABS.register(modBus);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onRenderBackground);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onRenderPost);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onMouseClicked);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onMouseReleased);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onScreenInitPre);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onScreenInitPost);
        NeoForge.EVENT_BUS.addListener(CreativeUi::onClientTick);
        NeoForge.EVENT_BUS.addListener(ForeverTabs::onClientCommands);
    }

    private static void onClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("forevertabs")
                .then(Commands.literal("order").executes(ctx -> {
                    CreativeUi.openOrderScreen = true;
                    return 1;
                }))
                .then(Commands.literal("reload").executes(ctx -> {
                    TabConfig.load();
                    BannerRenderer.clearCache();
                    boolean ok = TabBuilder.rebuildNow();
                    ctx.getSource().sendSuccess(() -> Component.literal(ok
                            ? "[Forever Tabs] Config and banners reloaded. Reopen the inventory."
                            : "[Forever Tabs] Config reloaded; open the creative inventory once to apply."), false);
                    return 1;
                })));
    }
}
