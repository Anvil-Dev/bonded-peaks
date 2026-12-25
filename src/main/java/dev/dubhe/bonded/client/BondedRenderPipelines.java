package dev.dubhe.bonded.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/** 注册物品栏快捷按钮使用的解析圆角背景与单图块双通道 SDF 图标渲染管线。 */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID, value = Dist.CLIENT)
public final class BondedRenderPipelines {
    private static final RenderPipeline.Snippet GUI_TEXTURED_SNIPPET = RenderPipeline
        .builder(RenderPipelines.GLOBALS_SNIPPET)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withVertexShader("core/position_tex_color")
        .withFragmentShader("core/position_tex_color")
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .buildSnippet();

    /** 物品栏快捷按钮圆角矩形背景（解析 SDF）。 */
    public static final RenderPipeline INVENTORY_BUTTON_BG = inventoryButtonPipeline(
        "inventory_button_bg",
        "core/inventory_button_bg"
    );
    public static final GuiPipeline INVENTORY_BUTTON_BG_GUI = GuiPipeline.of(() -> INVENTORY_BUTTON_BG);

    /** 物品栏快捷按钮图标（单图块双通道 SDF）。 */
    public static final RenderPipeline INVENTORY_ICON_SDF = inventoryButtonPipeline(
        "inventory_icon_sdf",
        "core/inventory_icon_sdf"
    );
    public static final GuiPipeline INVENTORY_ICON_SDF_GUI = GuiPipeline.of(() -> INVENTORY_ICON_SDF);

    private static RenderPipeline inventoryButtonPipeline(String name, String fragmentShader) {
        return RenderPipeline.builder(GUI_TEXTURED_SNIPPET)
            .withLocation(BondedPeaks.id("pipeline/" + name))
            .withVertexShader(BondedPeaks.id("core/inventory_button"))
            .withFragmentShader(BondedPeaks.id(fragmentShader))
            .build();
    }

    private BondedRenderPipelines() {
    }

    @SubscribeEvent
    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerStaticPipeline(INVENTORY_BUTTON_BG, RenderPassLayouts.COLOR_ONLY);
        event.registerStaticPipeline(INVENTORY_ICON_SDF, RenderPassLayouts.COLOR_ONLY);
    }
}
