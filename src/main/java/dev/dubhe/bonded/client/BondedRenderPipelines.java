package dev.dubhe.bonded.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.client.renderer.RenderPipelines;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/** 注册物品栏快捷按钮使用的解析圆角背景与单图块双通道 SDF 图标渲染管线。 */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID, value = Dist.CLIENT)
public final class BondedRenderPipelines {
    /** 物品栏快捷按钮圆角矩形背景（解析 SDF）。 */
    public static final RenderPipeline INVENTORY_BUTTON_BG = inventoryButtonPipeline(
        "inventory_button_bg",
        "core/inventory_button_bg"
    );

    /** 物品栏快捷按钮图标（单图块双通道 SDF）。 */
    public static final RenderPipeline INVENTORY_ICON_SDF = inventoryButtonPipeline(
        "inventory_icon_sdf",
        "core/inventory_icon_sdf"
    );

    private static RenderPipeline inventoryButtonPipeline(String name, String fragmentShader) {
        return RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(BondedPeaks.id("pipeline/" + name))
            .withVertexShader(BondedPeaks.id("core/inventory_button"))
            .withFragmentShader(BondedPeaks.id(fragmentShader))
            .build();
    }

    private BondedRenderPipelines() {
    }

    @SubscribeEvent
    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(INVENTORY_BUTTON_BG);
        event.registerPipeline(INVENTORY_ICON_SDF);
    }
}
