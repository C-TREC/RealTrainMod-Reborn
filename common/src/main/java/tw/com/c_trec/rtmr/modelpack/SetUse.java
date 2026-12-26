package tw.com.c_trec.rtmr.modelpack;

import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Who uses a model set, for {@link IdleModelUnload}: the entities and block entities whose ResourceState looked the set
 * up, the states that belong to neither (wires, items) and callers that asked ModelPackManager for the set directly.
 * Everything is held weakly.
 */
public final class SetUse {
    private static final int MIN_COMPACT = 64;

    private final List<WeakReference<Object>> owners = new ArrayList<>();
    private int compactAt = MIN_COMPACT;
    private WeakReference<Object> token;
    private volatile boolean asked;
    /** the set that built what this set uses, when this set took it over; it lives as long as that content anyway */
    private ModelSetBase<?> builder;
    /** the unloaded set this one stands for: its content is taken over while something still has it */
    private WeakReference<ModelSetBase<?>> unloaded;

    /**
     * any thread: a ResourceState looked the set up for the entity / block entity {@code owner}. Without an owner the
     * state itself counts, by the token it keeps as long as it has the set.
     */
    @Nullable
    public synchronized Object hold(@Nullable Object owner) {
        if (owner != null) {
            if (this.owners.size() >= this.compactAt) {
                this.owners.removeIf(ref -> ref.get() == null);
                this.compactAt = Math.max(MIN_COMPACT, this.owners.size() * 2);
            }
            this.owners.add(new WeakReference<>(owner));
            return null;
        }
        Object held = this.token == null ? null : this.token.get();
        if (held == null) {
            held = new Object();
            this.token = new WeakReference<>(held);
        }
        return held;
    }

    public void asked() {
        this.asked = true;
    }

    /**
     * whether an owner is still in its world, a state without an owner is left, or the set was asked for since the last
     * call. Being reachable is not enough for an owner: renderers and scripts remember the objects they have drawn.
     */
    synchronized boolean inUse(Predicate<Object> inWorld) {
        boolean was = this.asked;
        this.asked = false;
        if (was || this.token != null && this.token.get() != null) return true;
        for (WeakReference<Object> ref : this.owners) {
            Object owner = ref.get();
            if (owner != null && inWorld.test(owner)) return true;
        }
        this.owners.clear();
        return false;
    }

    /** {@code owner} is the set this belongs to, {@code old} the set it replaces */
    static void replaces(ModelSetBase<?> owner, ModelSetBase<?> old) {
        ModelSetBase<?> built = old.use.builder != null ? old.use.builder : old;
        owner.use.unloaded = new WeakReference<>(built);
    }

    /** the set to take the content from, null when it is gone (or there was none) */
    @Nullable
    ModelSetBase<?> takeOver() {
        ModelSetBase<?> old = this.unloaded == null ? null : this.unloaded.get();
        this.unloaded = null;
        this.builder = old;
        return old;
    }
}
