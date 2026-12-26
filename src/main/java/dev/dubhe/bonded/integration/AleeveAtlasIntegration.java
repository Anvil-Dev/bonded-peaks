package dev.dubhe.bonded.integration;

import dev.anvilcraft.lib.v2.integration.Integration;
import dev.dubhe.map.AleeveAtlas;
import dev.dubhe.map.team.TeamProviders;

/** AnvilLib 仅在 Atlas 存在时加载本适配器，注册发生在全部模组完成构造之后。 */
@Integration(value = "aleeve_atlas", version = "[0.0.1,)")
public final class AleeveAtlasIntegration {
    public void apply() {
        TeamProviders.register(new BondedTeamProvider());
        TeamProviders.select(AleeveAtlas.CONFIG.team.provider);
    }

    public void applyClient() {
        AleeveAtlasClientIntegration.init();
    }
}
