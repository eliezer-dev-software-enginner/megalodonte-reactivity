package megalodonte;

import megalodonte.base.state.ReadableState;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Computed state that automatically recalculates its value when dependencies change.
 * ComputedState is useful for derived values that depend on other states.
 * 
 * <p>ComputedState automatically subscribes to its dependencies and
 * recalculates when any of them change. The computation is lazy
 * and cached until dependencies change.</p>
 *
 * <p>More precisely, the value is computed eagerly: once per dependency while subscribing
 * (each subscription delivers the current value immediately) and once more at the end of
 * construction, then again on every dependency change. {@link #get()} returns the cached
 * result. Listeners are notified only when the result differs ({@link java.util.Objects#equals}),
 * synchronously on the thread that changed the dependency (the JavaFX Application Thread for
 * UI states). Only the listed dependencies are tracked: a state read inside {@code compute}
 * but not passed as a dependency does not trigger recomputation.</p>
 *
 * <p>Lifetime: the dependency subscriptions last until {@link #close()}. When the computed
 * state is created while a screen renders, those subscriptions also belong to the render's
 * {@code SubscriptionScope} and stop when that render is discarded, so a computed state that
 * must outlive one render should be created outside it (for example in a screen field
 * initialized before rendering).</p>
 * 
 * <h2>Example Usage:</h2>
 * <pre>{@code
 * State<String> firstName = State.of("John");
 * State<String> lastName = State.of("Doe");
 * 
 * // Computed full name that updates when either first or last name changes
 * ComputedState<String> fullName = ComputedState.of(
 *     () -> firstName.get() + " " + lastName.get(),
 *     firstName, lastName // Dependencies
 * );
 * 
 * fullName.subscribe(name -> System.out.println("Full name: " + name));
 * 
 * firstName.set("Jane"); // Automatically triggers fullName update
 * }</pre>
 * 
 * @param <T> type of computed value
 * @author Eliezer
 * @since 1.0.0
 */
public class ComputedState<T> implements ReadableState<T>, AutoCloseable {
    private final List<megalodonte.base.state.Subscription> dependencies = new java.util.ArrayList<>();

    private volatile T value;

    /**
     * Subscribes to every dependency and computes the initial value. If a dependency
     * subscription or the computation throws, the subscriptions made so far are closed before
     * the exception propagates.
     *
     * @param compute produces the value from the dependencies
     * @param deps    states whose changes trigger a recomputation
     */
    private ComputedState(Supplier<T> compute,
                           ReadableState<?>... deps) {

        // Recomputes and notifies only on a real change; listeners get a snapshot copy so they may unsubscribe.
        Runnable recompute = () -> {
            T newValue = compute.get();
            if (!java.util.Objects.equals(value, newValue)) {
                value = newValue;
                List.copyOf(listeners).forEach(l -> l.accept(value));
            }
        };

        try {
            for (ReadableState<?> dep : deps) dependencies.add(dep.observe(e -> recompute.run()));
            recompute.run();
        } catch (RuntimeException error) {
            close();
            throw error;
        }
    }

    private final List<Consumer<T>> listeners = new java.util.ArrayList<>();

    /**
     * Returns the cached result of the last computation; it does not run {@code compute}.
     *
     * @return the computed value, possibly {@code null}
     */
    @Override
    public T get() {
        return value;
    }

    /**
     * Adds a listener and calls it immediately with the current value. The listener is also
     * registered in the global {@link ListenerManager} (and so in the active render scope),
     * which removes it on {@link ListenerManager#disposeAll()} or when the scope closes.
     * If the immediate call throws, the listener is removed and the exception propagates.
     *
     * @param listener called with the current value and with each distinct new value
     */
    @Override
    public void subscribe(Consumer<T> listener) {
        listeners.add(listener);
        ListenerManager.register(listener, () -> unsubscribe(listener));
        try { listener.accept(value); }
        catch (RuntimeException error) { unsubscribe(listener); throw error; }
    }

    /**
     * Tells whether the cached value is null.
     *
     * @return {@code true} if the last computation produced {@code null}
     */
    @Override
    public boolean isNull() {
        return get() == null;
    }

    /**
     * Removes a listener and its {@link ListenerManager} registration.
     *
     * @param listener the exact listener instance that was subscribed
     * @return {@code true} if it was subscribed and has been removed
     */
    @Override public boolean unsubscribe(Consumer<T> listener) {
        ListenerManager.unregister(listener);
        return listeners.remove(listener);
    }
    /**
     * Stops tracking the dependencies and removes every listener. The last value stays
     * readable through {@link #get()} but no longer changes. Closing twice is harmless.
     */
    @Override public void close() {
        dependencies.forEach(megalodonte.base.state.Subscription::close);
        dependencies.clear();
        List.copyOf(listeners).forEach(this::unsubscribe);
    }

    /**
     * Creates a new computed state with the specified computation and dependencies.
     * 
     * @param <T> type of computed value
     * @param compute function that computes the value
     * @param deps states this computed state depends on
     * @return a new ComputedState instance
     * @throws RuntimeException any exception thrown by {@code compute} during the initial computation
     */
    public static <T> ComputedState<T> of(Supplier<T> compute,
                                           ReadableState<?>... deps) {
        return new ComputedState<>(compute, deps);
    }
}
