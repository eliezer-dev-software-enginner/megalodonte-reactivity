package megalodonte;

import megalodonte.base.state.ReadableState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Keeps a list of components in step with a list state, building one component per item.
 *
 * <p>Reconciliation is positional, not keyed: after each change, index {@code i} keeps its
 * component when the new item at {@code i} is {@link java.util.Objects#equals equal} to the
 * previous one, gets a new component from the factory when it differs, and extra trailing
 * components are dropped. Removing the first of three items therefore rebuilds the two
 * components that shifted left. An item mutated in place and published again (for example
 * with {@code ListState.refresh()}) is still equal to itself, so its component is not rebuilt.
 *
 * <p>The factory runs synchronously on the thread that changes the state (the JavaFX
 * Application Thread for UI states). The subscription starts in the constructor and lasts
 * until {@link #close()}, or until the {@code SubscriptionScope} of the render that created
 * this object closes.
 *
 * @param <T> the data item type
 * @param <C> the component type
 */
public class ForEachState<T, C> implements megalodonte.base.state.ForEachState<T, C>, AutoCloseable {
    private final megalodonte.base.state.Subscription subscription;

    private final ReadableState<List<T>> state;
    private final Function<T, C> componentFactory;
    private final List<C> components = new ArrayList<>();
    private final List<T> lastItems = new ArrayList<>();

    // Guards components/lastItems so getComponents() from another thread sees a consistent snapshot.
    private final Object lock = new Object();

    /**
     * Subscribes to the state; the immediate notification builds the initial components.
     *
     * @param state            the list to follow
     * @param componentFactory builds the component for one item
     */
    private ForEachState(ReadableState<List<T>> state, Function<T, C> componentFactory) {
        this.state = state;
        this.componentFactory = componentFactory;

        subscription = state.observe(this::reconcile);
    }

    /**
     * Creates the mapping and builds the components for the current items right away.
     *
     * @param state            the list to follow; a {@code null} list counts as empty
     * @param componentFactory builds the component for one item; called once per new or changed item
     * @param <T>              the data item type
     * @param <C>              the component type
     * @return a live mapping; close it when the components are discarded
     */
    public static <T, C> ForEachState<T, C> of(ReadableState<List<T>> state, Function<T, C> componentFactory) {
        return new ForEachState<>(state, componentFactory);
    }

    /**
     * Returns the components for the current items, in item order.
     *
     * @return a new list (a snapshot); later state changes do not alter it
     */
    @Override
    public List<C> getComponents() {
        synchronized (lock) {
            return new ArrayList<>(components);
        }
    }

    /**
     * Returns the list state being followed.
     *
     * @return the source state
     */
    @Override
    public ReadableState<List<T>> getState() {
        return state;
    }
    /**
     * Stops following the state. The components built so far are kept; closing twice is harmless.
     */
    @Override public void close() { subscription.close(); }

    /**
     * Brings the components in line with a new item list, as described in the class comment.
     * If the factory throws, the lists stay partly updated and the exception propagates to
     * the code that changed the state.
     *
     * @param newItems the new items; {@code null} is treated as an empty list
     */
    private void reconcile(List<T> newItems) {
        if (newItems == null) {
            newItems = new ArrayList<>();
        }

        synchronized (lock) {
            // Drop surplus entries from the end so the remaining indexes still line up.
            for (int i = lastItems.size() - 1; i >= newItems.size(); i--) {
                components.remove(i);
                lastItems.remove(i);
            }

            for (int i = 0; i < newItems.size(); i++) {
                T newItem = newItems.get(i);

                if (i < lastItems.size()) {
                    T oldItem = lastItems.get(i);
                    if (!java.util.Objects.equals(oldItem, newItem)) {
                        C newComponent = componentFactory.apply(newItem);
                        components.set(i, newComponent);
                        lastItems.set(i, newItem);
                    }
                } else {
                    C newComponent = componentFactory.apply(newItem);
                    components.add(newComponent);
                    lastItems.add(newItem);
                }
            }
        }
    }
}
