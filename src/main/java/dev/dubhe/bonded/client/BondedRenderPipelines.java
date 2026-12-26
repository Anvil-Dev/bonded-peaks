package dev.dubhe.bonded.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.dubhe.bonded.BondedPeaks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 注册物品栏快捷按钮使用的解析圆角背景与单图块双通道 SDF 图标着色器与 RenderType。 */
@EventBusSubscriber(modid = BondedPeaks.MOD_ID, value = Dist.CLIENT)
public final class BondedRenderPipelines extends RenderType {
    private static final List<ShaderProgram> SHADERS = new ArrayList<>();

    /** 物品栏快捷按钮圆角矩形背景（解析 SDF）。 */
    public static final Function<ResourceLocation, RenderType> INVENTORY_BUTTON_BG = buttonShader("inventory_button_bg");

    /** 物品栏快捷按钮图标（单图块双通道 SDF）。 */
    public static final Function<ResourceLocation, RenderType> INVENTORY_ICON_SDF = buttonShader("inventory_icon_sdf");

    private BondedRenderPipelines() {
        super("bonded_button_shaders", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
            1536, false, false, () -> {}, () -> {});
    }

    private static Function<ResourceLocation, RenderType> buttonShader(String name) {
        ShaderProgram program = new ShaderProgram(
            BondedPeaks.id("core/" + name),
            DefaultVertexFormat.POSITION_TEX_COLOR,
            ShaderDefines.EMPTY
        );
        SHADERS.add(program);
        Map<ResourceLocation, RenderType> cache = new HashMap<>();
        return texture -> cache.computeIfAbsent(texture, key -> create(
            "bonded_" + name,
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            CompositeState.builder()
                .setShaderState(new ShaderStateShard(program))
                .setTextureState(new TextureStateShard(key, TriState.FALSE, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setDepthTestState(NO_DEPTH_TEST)
                .setWriteMaskState(COLOR_WRITE)
                .setCullState(NO_CULL)
                .createCompositeState(false)
        ));
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        SHADERS.forEach(event::registerShader);
    }
}
