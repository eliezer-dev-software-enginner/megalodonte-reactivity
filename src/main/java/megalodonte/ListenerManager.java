package megalodonte;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Global registry of listeners added by {@code ComputedState} and {@code ListState}, used to
 * release them in bulk.
 *
 * <p>Each registration is also handed to the active {@code SubscriptionScope}, so listeners
 * added while a screen renders are cleaned up when that render is discarded. Listeners added
 * outside a render stay registered until they unsubscribe or {@link #disposeAll()} runs.
 * The registry is a plain static list without synchronization: use it only from the JavaFX
 * Application Thread.
 */
public class ListenerManager {

    /**
     * One registration.
     *
     * @param listener the registered listener, matched by identity in {@link #unregister(Consumer)}
     * @param cleanup  removes the listener from its state
     */
    private record Entry(Consumer<?> listener, Runnable cleanup) { }
    private static final List<Entry> listeners = new ArrayList<>();
    //private static int disposeCount = 0;

    /**
     * Tracks a listener that needs no cleanup action; it only counts in
     * {@link #getListenerCount()} until unregistered or disposed.
     *
     * @param listener the listener to track
     */
    public static void register(Consumer<?> listener) {
        register(listener, () -> {});
    }
    /**
     * Tracks a listener and the action that detaches it. When a render scope is active, the
     * scope runs the cleanup and drops the entry when it closes.
     *
     * @param listener the listener to track; the same instance may be registered more than once
     * @param cleanup  detaches the listener from its state; run by {@link #disposeAll()} or the scope
     */
    public static void register(Consumer<?> listener, Runnable cleanup) {
        Entry entry = new Entry(listener, cleanup);
        listeners.add(entry);
        megalodonte.base.state.SubscriptionScope.onClose(() -> {
            try { cleanup.run(); } finally { listeners.remove(entry); }
        });
    }

    /**
     * Forgets the oldest registration of {@code listener} without running its cleanup; states
     * call it from their own {@code unsubscribe}, after or while detaching the listener.
     *
     * @param listener the exact listener instance (compared by identity)
     * @return {@code true} if a registration was found and removed
     */
    public static boolean unregister(Consumer<?> listener) {
        for (int i = 0; i < listeners.size(); i++) {
            if (listeners.get(i).listener() == listener) { listeners.remove(i); return true; }
        }
        return false;
    }

    /**
     * Number of tracked registrations, useful to spot leaked listeners.
     *
     * @return the current count
     */
    public static int getListenerCount() {
        return listeners.size();
    }

    /**
     * Detaches every tracked listener from its state and empties the registry. The list is
     * cleared before the cleanups run, so cleanups that call {@link #unregister(Consumer)}
     * find nothing to remove. Affects listeners of every screen and window, not just the
     * current one. If a cleanup throws, the remaining cleanups do not run.
     */
    public static void disposeAll() {
        //int countBefore = listeners.size();
        //System.out.println("[" + (++disposeCount) + "] Sem dar dispose, a aplicacao esta consumindo " + countBefore + " listeners ainda abertos");
        
        List<Entry> snapshot = List.copyOf(listeners);
        listeners.clear();
        snapshot.forEach(entry -> entry.cleanup().run());
        
        //System.out.println("[" + disposeCount + "] Após o dispose, a aplicacao agora tem 0 listeners abertos");
    }
}
