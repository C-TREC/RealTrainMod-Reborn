package tw.com.c_trec.rtmr.render;

import jp.ngt.rtm.RTMConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderPerf;
import tw.com.c_trec.rtmr.rail.RoadbedSnow;

/**
 * the render options of rtm.cfg (category Render, RTMConfig) into the client's
 * render switches, after every config sync (start-up, RTM config screen Done). A JVM switch
 * {@code -Drtm.perf.crossbatch / instanced / trainreplay / animsmooth / railthrottle / railthrottle.near / railthrottle.budget / railthrottle.stale / railnear
 * / iriscull / replaybake / crossgroup / mergebake / railprewarm / railprewarm.budget / wirereplay / wireregion / bereplay / beregion} given at
 * start-up wins over the file (troubleshooting). One option, replayUnchangedModels, feeds
 * trainreplay / railnear / wirereplay / bereplay and one, replayRegionMerge, feeds wireregion / beregion; each JVM switch still
 * sets its part alone.
 */
@Environment(EnvType.CLIENT)
public final class RenderConfig {
    private RenderConfig() {
    }

    public static void apply() {
        RenderPerf.crossbatch = bool("rtm.perf.crossbatch", RTMConfig.crossBlockEntityBatching);
        RenderPerf.instanced = bool("rtm.perf.instanced", RTMConfig.instancedBatchFallback);
        RailScriptThrottle.enabled = bool("rtm.perf.railthrottle", RTMConfig.distantRailScriptThrottle);
        VehicleRenderCache.enabled = bool("rtm.perf.trainreplay", RTMConfig.replayUnchangedModels);
        AnimSmoothing.enabled = bool("rtm.perf.animsmooth", RTMConfig.smoothVehicleAnimation);
        RailScriptThrottle.nearBlocks = Math.max(0, Integer.getInteger("rtm.perf.railthrottle.near", RTMConfig.distantRailScriptNear));
        RailScriptThrottle.budgetMs = Math.max(0.0D, dbl("rtm.perf.railthrottle.budget", RTMConfig.distantRailScriptBudgetMs));
        RailScriptThrottle.maxStaleMs = Math.max(0, Integer.getInteger("rtm.perf.railthrottle.stale", RTMConfig.distantRailScriptMaxStaleMs));
        RailScriptThrottle.nearReplay = bool("rtm.perf.railnear", RTMConfig.replayUnchangedModels);
        RenderPerf.iriscull = bool("rtm.perf.iriscull", RTMConfig.shaderPackViewCulling);
        boolean bake = bool("rtm.perf.replaybake", RTMConfig.bakeReplayedDraws);
        if (!bake && RenderPerf.replaybake) tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.freeReplayBakes();
        RenderPerf.replaybake = bake;
        RenderPerf.crossgroup = bool("rtm.perf.crossgroup", RTMConfig.groupBlockEntityDrawsByState);
        RailListPrewarm.enabled = bool("rtm.perf.railprewarm", RTMConfig.railListPrewarm);
        RailListPrewarm.budgetMs = Math.max(0.0D, dbl("rtm.perf.railprewarm.budget", RTMConfig.railListPrewarmBudgetMs));
        WiringRenderCache.CACHE.enabled = bool("rtm.perf.wirereplay", RTMConfig.replayUnchangedModels);
        boolean regions = bool("rtm.perf.wireregion", RTMConfig.replayRegionMerge);
        if (!regions && WiringRenderCache.CACHE.sections.enabled && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) WiringRenderCache.CACHE.sections.clear();
        WiringRenderCache.CACHE.sections.enabled = regions;
        tw.com.c_trec.rtmr.render.retained.BlockEntityKinds.configure(bool("rtm.perf.bereplay", RTMConfig.replayUnchangedModels), bool("rtm.perf.beregion", RTMConfig.replayRegionMerge));
        RoadbedSnow.configure(RTMConfig.snowOnRoadbed, RTMConfig.snowFadeDistance);
        // decided when a list is compiled: the lists are compiled again with the new value
        boolean mergebake = bool("rtm.perf.mergebake", RTMConfig.mergeTransformedListDraws);
        if (mergebake != RenderPerf.mergebake) {
            RenderPerf.mergebake = mergebake;
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.requestMeshRebuild();
        }
    }

    private static boolean bool(String key, boolean config) {
        String v = System.getProperty(key);
        return v == null ? config : !"false".equals(v);
    }

    private static double dbl(String key, double config) {
        String v = System.getProperty(key);
        if (v == null) return config;
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return config;
        }
    }
}
