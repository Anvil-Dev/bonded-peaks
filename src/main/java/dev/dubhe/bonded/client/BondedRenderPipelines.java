package dev.dubhe.bonded.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 注册物品栏快捷按钮使用的解析圆角背景与单图块双通道 SDF 图标着色器与 RenderType。 */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID, value = Dist.CLIENT)
public final class BondedRenderPipelines extends RenderType {
    private static final Map<String, ShaderInstance> SHADERS = new HashMap<>();
    private static final List<String> NAMES = new ArrayList<>();

    /** 物品栏快捷按钮圆角矩形背景（解析 SDF）。 */
    public static final Function<ResourceLocation, RenderType> INVENTORY_BUTTON_BG = buttonShader("inventory_button_bg");

    /** 物品栏快捷按钮图标（单图块双通道 SDF）。 */
    public static final Function<ResourceLocation, RenderType> INVENTORY_ICON_SDF = buttonShader("inventory_icon_sdf");

    private BondedRenderPipelines() {
        super("bonded_button_shaders", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
            1536, false, false, () -> {}, () -> {});
    }

    private static Function<ResourceLocation, RenderType> buttonShader(String name) {
        NAMES.add(name);
        Map<ResourceLocation, RenderType> cache = new HashMap<>();
        return texture -> cache.computeIfAbsent(texture, key -> create(
            "bonded_" + name,
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            CompositeState.builder()
                .setShaderState(new ShaderStateShard(() -> SHADERS.get(name)))
                .setTextureState(new TextureStateShard(key, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setDepthTestState(NO_DEPTH_TEST)
                .setWriteMaskState(COLOR_WRITE)
                .setCullState(NO_CULL)
                .createCompositeState(false)
        ));
    }

    public static void blit(
        GuiGraphics graphics,
        Function<ResourceLocation, RenderType> renderType,
        ResourceLocation texture,
        int x,
        int y,
        float u,
        float v,
        int width,
        int height,
        int regionWidth,
        int regionHeight,
        int textureWidth,
        int textureHeight,
        int color
    ) {
        var pose = graphics.pose().last().pose();
        var vertices = graphics.bufferSource().getBuffer(renderType.apply(texture));
        float u0 = u / textureWidth;
        float u1 = (u + regionWidth) / textureWidth;
        float v0 = v / textureHeight;
        float v1 = (v + regionHeight) / textureHeight;
        vertices.addVertex(pose, x, y, 0).setUv(u0, v0).setColor(color);
        vertices.addVertex(pose, x, y + height, 0).setUv(u0, v1).setColor(color);
        vertices.addVertex(pose, x + width, y + height, 0).setUv(u1, v1).setColor(color);
        vertices.addVertex(pose, x + width, y, 0).setUv(u1, v0).setColor(color);
        graphics.flush();
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        for (String name : NAMES) {
            event.registerShader(
                new ShaderInstance(
                    event.getResourceProvider(),
                    BondedPeaks.id(name),
                    DefaultVertexFormat.POSITION_TEX_COLOR
                ),
                shader -> SHADERS.put(name, shader)
            );
        }
    }
}
