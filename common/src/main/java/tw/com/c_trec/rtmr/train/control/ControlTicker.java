package tw.com.c_trec.rtmr.train.control;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import tw.com.c_trec.rtmr.api.train.TrainControl;
import tw.com.c_trec.rtmr.api.train.TrainControl.Channel;
import tw.com.c_trec.rtmr.api.train.TrainControl.Command;
import tw.com.c_trec.rtmr.api.train.TrainControl.Kind;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs the automatic control every server tick (EntityTrainBase#onVehicleUpdate, before updateSpeed): the control car
 * combines lever and requests of its formation into the effective command and syncs it; every other car copies its
 * control car's. Without any request, pull channel or RTM ATS brake nothing is computed and the synced value stays 0
 * (the lever is the effective notch, as before).
 */
public final class ControlTicker {
    /** the channel of RTM's own ATS (protection EB instead of moving the lever) */
    public static final String RTM_ATS = "rtm:ats";

    private ControlTicker() {
    }

    // ---- requests ----

    public static boolean request(EntityTrainBase car, String channelId, Kind kind, Command command, int ttlTicks) {
        if (car == null || car.level().isClientSide || channelId == null || channelId.isEmpty() || kind == null || command == null) {
            return false;
        }
        long now = car.level().getGameTime();
        // one request per channel and formation: an earlier one (on any car) is replaced, keeping since when it is active
        long since = -1L;
        for (EntityTrainBase member : members(car)) {
            ControlRequests q = member.rtmrControlRequests(false);
            if (q != null) {
                long s = q.sinceOf(channelId, now);
                if (s >= 0L && (since < 0L || s < since)) {
                    since = s;
                }
                q.remove(channelId);
            }
        }
        car.rtmrControlRequests(true).put(channelId, kind, command, ttlTicks, now, since >= 0L ? since : now);
        return true;
    }

    public static void release(EntityTrainBase car, String channelId) {
        if (car == null || car.level().isClientSide || channelId == null) {
            return;
        }
        for (EntityTrainBase member : members(car)) {
            ControlRequests q = member.rtmrControlRequests(false);
            if (q != null) {
                q.remove(channelId);
            }
        }
    }

    /** the cars of the formation of {@code car} (only the car without a formation) */
    static List<EntityTrainBase> members(EntityTrainBase car) {
        List<EntityTrainBase> list = new ArrayList<>(4);
        Formation f = car.getFormation();
        if (f != null) {
            for (FormationEntry e : f.entries) {
                if (e != null && e.train != null && !list.contains(e.train)) {
                    list.add(e.train);
                }
            }
        }
        if (!list.contains(car)) {
            list.add(car);
        }
        return list;
    }

    // ---- pack scripts (EntityTrainBase#requestControl...) ----

    /**
     * a request from a pack script: for the script's own formation only, the channel id prefixed with the pack
     * ("pack:&lt;pack&gt;/&lt;channel&gt;"); a misuse is reported once and ignored
     */
    public static boolean scriptRequest(EntityTrainBase car, String channel, String kind, Command command, int ttl) {
        try {
            if (car.level().isClientSide) {
                reportOnce("client:" + channel, "a pack script asked for train control on the client (server only), ignored: " + channel, null);
                return false;
            }
            Kind k = parseKind(kind);
            if (k == null || channel == null || channel.isEmpty()) {
                reportOnce("arg:" + channel + ":" + kind, "a pack script asked for train control with channel '" + channel + "' and kind '" + kind
                        + "' (kinds: PROTECTION, AUTOMATIC, ASSIST), ignored", null);
                return false;
            }
            return request(car, scriptChannel(car, channel), k, command, ttl);
        } catch (Throwable t) {
            // called by pack scripts, which never crash the game
            reportOnce("err:" + channel, "a pack script's train control request failed, ignored: " + channel, t);
            return false;
        }
    }

    public static void scriptRelease(EntityTrainBase car, String channel) {
        try {
            if (!car.level().isClientSide && channel != null) {
                release(car, scriptChannel(car, channel));
            }
        } catch (Throwable t) {
            // called by pack scripts, which never crash the game
            reportOnce("err:" + channel, "a pack script's train control release failed, ignored: " + channel, t);
        }
    }

    static String scriptChannel(EntityTrainBase car, String channel) {
        TrainConfig cfg = car.getResourceState().getResourceSet().getConfig();
        String pack = cfg.serverScriptPath != null ? tw.com.c_trec.rtmr.compat.script.PackPersona.packOf(cfg.serverScriptPath) : null;
        return "pack:" + (pack != null ? pack : cfg.getName()) + "/" + channel;
    }

    static Kind parseKind(String kind) {
        if (kind == null) {
            return null;
        }
        try {
            return Kind.valueOf(kind.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    static void reportOnce(String key, String message, Throwable t) {
        if (REPORTED.add(key)) {
            if (t != null) {
                RTMCore.LOGGER.error("[RTM] {} (reported once)", message, t);
            } else {
                RTMCore.LOGGER.warn("[RTM] {} (reported once)", message);
            }
        }
    }

    // ---- every tick ----

    /** server, every car, before updateSpeed */
    public static void tick(EntityTrainBase car) {
        if (!car.isControlCar()) {
            car.rtmrSetControlResult(null);
            car.rtmrDropControlRuntime();
            Formation f = car.getFormation();
            EntityTrainBase cc = f != null ? f.getControlCar() : null;
            if (cc != null && cc != car && !cc.isRemoved() && cc.isControlCar()) {
                int packed = cc.rtmrControlPacked();
                car.rtmrSetControlSync(packed, packed != 0 ? cc.getControlSource() : "");
            } else {
                car.rtmrSetControlSync(0, "");
            }
            return;
        }
        ControlResult prev = car.getControlResult();
        ControlResult r = compute(car);
        car.rtmrSetControlResult(r);
        car.rtmrSetControlSync(r != null ? r.pack() : 0, r != null ? r.source : "");
        // brake release sound by the effective command while an automatic system took part last tick (setNotch plays
        // it for the lever otherwise). Starting to take part cannot release a brake: the strongest brake always wins.
        int release = releaseSound(prev, r, car.getNotch());
        if (release != RELEASE_NONE && car.getFormation() != null) {
            car.rtmrPlayFormationBrakeRelease(release == RELEASE_STRONG);
        }
    }

    public static final int RELEASE_NONE = 0, RELEASE_WEAK = 1, RELEASE_STRONG = 2;

    /**
     * the brake release sound of this tick while an automatic system took part last tick ({@code prev} != null), by
     * the effective notch as setNotch does it for the lever: the brake got weaker, strong when released to N or power
     */
    public static int releaseSound(ControlResult prev, ControlResult now, int lever) {
        if (prev == null || prev.notch >= 0) {
            return RELEASE_NONE;
        }
        int after = now != null ? now.notch : lever;
        return after > prev.notch ? (after >= 0 ? RELEASE_STRONG : RELEASE_WEAK) : RELEASE_NONE;
    }

    private static ControlResult compute(EntityTrainBase car) {
        int lever = car.getNotch();
        List<Channel> channels = TrainControl.channels();
        Formation f = car.getFormation();
        boolean any = !channels.isEmpty();
        // fast path: nothing pushed, no ATS brake, no pull channel
        if (!any) {
            if (f != null) {
                for (FormationEntry e : f.entries) {
                    if (e != null && e.train != null && hasAnything(e.train)) {
                        any = true;
                        break;
                    }
                }
            }
            any |= hasAnything(car);
        }
        ControlRuntime rt = car.rtmrControlRuntime(false);
        if (!any) {
            if (rt != null) {
                car.rtmrDropControlRuntime();
            }
            return null;
        }

        long now = car.level().getGameTime();
        List<ControlArbiter.Entry> entries = new ArrayList<>();
        boolean latched = false;
        List<EntityTrainBase> members = members(car);
        for (EntityTrainBase m : members) {
            latched |= m.rtmrIsAtsLatched();
            ControlRequests q = m.rtmrControlRequests(false);
            if (q != null && !q.isEmpty()) {
                q.collect(now, entries);
            }
        }
        if (rt == null) {
            rt = car.rtmrControlRuntime(true);
            rt.lastLever = lever;
        }
        if (!channels.isEmpty()) {
            for (Channel ch : channels) {
                Command c = null;
                String id = null;
                Kind kind = null;
                try {
                    id = ch.id();
                    kind = ch.kind();
                    c = id != null && kind != null ? ch.poll(car) : null;
                } catch (Throwable t) {
                    // channels are add-on code, which never breaks the game
                    reportOnce("channel:" + ch.getClass().getName(), "train control channel " + ch.getClass().getName() + " failed, skipped", t);
                }
                if (c != null) {
                    Long since = rt.pullSince.get(id);
                    if (since == null) {
                        rt.pullSince.put(id, since = now);
                    }
                    entries.add(new ControlArbiter.Entry(id, kind, c, since));
                } else if (id != null) {
                    rt.pullSince.remove(id);
                }
            }
        }
        if (latched) {
            entries.add(new ControlArbiter.Entry(RTM_ATS, Kind.PROTECTION, Command.emergency(), 0L));
        }
        // an activation that is gone is no longer taken over
        if (!rt.suspended.isEmpty()) {
            for (Iterator<java.util.Map.Entry<String, Long>> it = rt.suspended.entrySet().iterator(); it.hasNext(); ) {
                java.util.Map.Entry<String, Long> s = it.next();
                if (entries.stream().noneMatch(e -> e.id().equals(s.getKey()) && e.since() == s.getValue())) {
                    it.remove();
                }
            }
        }

        TrainConfig cfg = car.getResourceState().getResourceSet().getConfig();
        CarProfile p = cfg.getControlProfile();
        if (RTMConfig.driverOverridesAuto && lever != rt.lastLever && lever > 0) {
            // the driver moved the lever to a power notch: the AUTOMATIC channel in charge ends
            ControlArbiter.Entry auto = ControlArbiter.activeAutomatic(entries, rt.suspended);
            if (auto != null) {
                rt.suspended.put(auto.id(), auto.since());
                notifyOverride(car, auto.id(), channels);
            }
        }
        rt.lastLever = lever;
        if (entries.isEmpty()) {
            return null;
        }
        ControlResult r = ControlArbiter.arbitrate(p, lever, entries, rt.suspended, null);

        // RTM ATS brake: released once the train stands and the driver put the lever to EB
        if (latched && car.getSpeed() == 0.0F && (!p.hasBrake() || lever <= p.emergencyNotch)) {
            for (EntityTrainBase m : members) {
                m.rtmrSetAtsLatched(false);
            }
        }
        return r;
    }

    private static boolean hasAnything(EntityTrainBase car) {
        ControlRequests q = car.rtmrControlRequests(false);
        return car.rtmrIsAtsLatched() || (q != null && !q.isEmpty());
    }

    private static void notifyOverride(EntityTrainBase car, String id, List<Channel> channels) {
        for (Channel ch : channels) {
            try {
                if (id.equals(ch.id())) {
                    ch.onDriverOverride(car);
                }
            } catch (Throwable t) {
                // channels are add-on code, which never breaks the game
                reportOnce("channel:" + ch.getClass().getName(), "train control channel " + ch.getClass().getName() + " failed, skipped", t);
            }
        }
        TrainControl.fireDriverOverride(car, id);
    }
}
