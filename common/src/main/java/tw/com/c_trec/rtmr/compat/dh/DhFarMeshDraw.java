package tw.com.c_trec.rtmr.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;

/**
 * The point in Distant Horizons' frame where RTMR draws its far models (FarMeshes): after DH has drawn its terrain into
 * its own colour and depth textures and before its fog pass, so the models are hidden behind far terrain and fogged
 * with it. Only DH's API: its textures (IDhApiRenderProxy), its matrices (DhApiRenderParam), this event. Not with a
 * shader pack (DH then draws through the pack; DhFarModels' boxes show instead). Only loaded with DH installed.
 */
final class DhFarMeshDraw extends DhApiBeforeFogRenderEvent {
    private boolean errorLogged;

    @Override
    public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
        if (!RTMConfig.distantHorizonsFarView) return;
        try {
            DhApiRenderParam p = event.value.getRenderParam();
            if (p == null || p.renderPass == EDhApiRenderPass.TRANSPARENT) return; // the deferred pass: drawn in the first
            if (IrisCompat.loaded() && IrisCompat.isShaderPackInUse()) return;
            if (DhApi.Delayed.renderProxy == null) return;
            DhApiResult<Integer> colour = DhApi.Delayed.renderProxy.getDhColorTextureGlId();
            DhApiResult<Integer> depth = DhApi.Delayed.renderProxy.getDhDepthTextureGlId();
            if (!colour.success || !depth.success || colour.payload <= 0 || depth.payload <= 0) return;
            boolean reverse = p.renderDefinition != null && p.renderDefinition.getDepthDirection() == EDhApiDepthDirection.REVERSE_Z;
            FarMeshes.draw(colour.payload, depth.payload, joml(p.dhProjectionMatrix), joml(p.dhModelViewMatrix), reverse);
        } catch (LinkageError | RuntimeException e) {
            if (!this.errorLogged) {
                this.errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: models could not be drawn into Distant Horizons' view (reported once)", e);
            }
        }
    }

    /** DH's matrices name their entries m(row)(column) */
    static Matrix4f joml(DhApiMat4f m) {
        return new Matrix4f(m.m00, m.m10, m.m20, m.m30, m.m01, m.m11, m.m21, m.m31, m.m02, m.m12, m.m22, m.m32, m.m03, m.m13, m.m23, m.m33);
    }
}
