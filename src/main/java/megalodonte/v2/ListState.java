package megalodonte.v2;

import megalodonte.ListenerManager;
import megalodonte.base.state.ReadableState;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Specialized reactive state for list operations.
 * Provides type-safe list manipulation methods while maintaining reactivity.
 * 
 * <h2>Example Usage:</h2>
 * <pre>{@code
 * ListState<String> names = ListState.of(Arrays.asList("Alice", "Bob"));
 * names.add("Charlie");
 * names.removeIf(name -> name.startsWith("A"));
 * }</pre>
 *
 * <p>Every mutator works copy-on-write: it builds a new list, stores it and notifies the
 * listeners with it, so a listener can compare the old and new list references. Change
 * detection in {@link #set(List)} is by reference, not by content. The list returned by
 * {@link #get()} is the live internal list; mutating it directly does not notify anyone
 * (call {@link #refresh()} afterwards, or use the mutators).</p>
 *
 * <p>Listeners run synchronously on the calling thread and the listener list is not
 * synchronized: use a {@code ListState} that feeds the UI only from the JavaFX Application
 * Thread. Subscriptions are registered in {@link ListenerManager}, so those made while a
 * screen renders are removed when that render is discarded.</p>
 * 
 * @param <E> type of elements in the list
 * @author Eliezer
 * @since 1.0.0
 */
public class ListState<E> implements ReadableState<List<E>> {

    private volatile List<E> value;
    private final List<Consumer<List<E>>> listeners = new ArrayList<>();

    /**
     * Creates the state with a private copy of {@code initial}, so later changes to the
     * caller's list are not seen.
     *
     * @param initial starting items; {@code null} gives an empty list
     */
    public ListState(List<E> initial) {
        this.value = initial != null ? new ArrayList<>(initial) : new ArrayList<>();
    }

    /**
     * Creates a new ListState with the specified initial list.
     * 
     * @param <E> type of elements
     * @param initial initial list
     * @return a new ListState instance
     */
    public static <E> ListState<E> of(List<E> initial) {
        return new ListState<>(initial);
    }


    /**
     * Creates a new ListState with the specified initial list.
     * (This overload takes no list: it starts empty, with a mutable internal list.)
     *
     * @param <E> type of elements
     * @return a new ListState instance with empty list
     */
    public static <E> ListState<E> ofEmpty() {
        return new ListState<>(List.of());
    }

    /**
     * Returns the current list value of this state.
     * This is the internal list, not a copy: mutating it changes the state silently.
     * 
     * @return current list; {@code null} only after {@code set(null)}
     */
    public List<E> get() {
        return value;
    }

    /**
     * Tells whether the list reference is null, which only happens after {@code set(null)}.
     *
     * @return {@code true} if the current list is null
     */
    @Override
    public boolean isNull() {
        return get() == null;
    }

    /**
     * Sets a new list for this state and notifies all subscribers if the list changed.
     * "Changed" means a different list instance; an equal copy still notifies. The list is
     * stored as given, not copied, so keep no other reference to it. {@code null} is accepted
     * but makes the mutators throw {@link NullPointerException} until a list is set again.
     * 
     * @param newList new list to set
     */
    public void set(List<E> newList) {
        // Identidade, não conteúdo: List.equals() compara elemento a elemento via equals() de
        // cada um. Métodos como updateIf() mutam um item já presente na lista e devolvem a
        // MESMA referência — a lista "nova" tem os mesmos objetos da antiga, então
        // Objects.equals() via conteúdo achava "igual" e cancelava a notificação, mesmo o
        // objeto tendo mudado de verdade (campos mutados in-place). == aqui só bloqueia o caso
        // realmente redundante: chamar set() de novo com a EXATA mesma referência de lista.
        if (this.value == newList) {
            return;
        }

        this.value = newList;

        for (var listener : List.copyOf(listeners)) {
            listener.accept(newList);
        }
    }

    /**
     * Subscribes to list changes and immediately calls the listener with the current list.
     * If that first call throws, the listener is removed and the exception propagates.
     * 
     * @param listener to be notified of list changes
     */
    public void subscribe(Consumer<List<E>> listener) {
        listeners.add(listener);
        ListenerManager.register(listener, () -> unsubscribe(listener));
        try { listener.accept(value); }
        catch (RuntimeException error) { unsubscribe(listener); throw error; }
    }

    /**
     * Subscribes to list changes WITHOUT firing immediately with the current value.
     * Use this when you only care about future changes, not the current state.
     * Contrast with {@link #subscribe(Consumer)}, which fires immediately on registration.
     * Remove it with {@link #unsubscribe(Consumer)}; it is also registered in
     * {@link ListenerManager} like {@code subscribe}.
     *
     * @param listener to be notified of list changes
     */
    public void onChange(Consumer<List<E>> listener) {
        listeners.add(listener);
        ListenerManager.register(listener, () -> unsubscribe(listener));
        // intencionalmente não chama listener.accept(value) aqui
    }

    /**
     * Removes a listener added with {@link #subscribe(Consumer)} or {@link #onChange(Consumer)}.
     *
     * @param listener the exact listener instance
     * @return {@code true} if it was registered and has been removed
     */
    @Override public boolean unsubscribe(Consumer<List<E>> listener) {
        ListenerManager.unregister(listener);
        return listeners.remove(listener);
    }

    /**
     * Forces notification of all listeners with the current list value,
     * without replacing the list reference.
     * <p>
     * Useful when items inside the list are mutated in-place and you need
     * to propagate the change reactively.
     * </p>
     * Derived views from {@link #filter(Predicate)} or {@link #map} compare their results
     * by content and do not forward a refresh whose filtered list is equal to the previous one.
     */
    public void refresh() {
        for (var listener : List.copyOf(listeners)) {
            listener.accept(value);
        }
    }

    /**
     * Adds an item to the end of the list and notifies listeners.
     * 
     * @param item item to be added
     */
    public void add(E item) {
        List<E> newList = new ArrayList<>(value);
        newList.add(item);
        set(newList);
    }

    /**
     * Adds all items from the specified collection to the list.
     * Listeners are notified even when the collection is empty.
     * 
     * @param items collection of items to be added
     * @throws IllegalArgumentException if items is null
     */
    public void addAll(java.util.Collection<? extends E> items) {
        if (items == null) {
            throw new IllegalArgumentException("Items collection cannot be null");
        }
        
        List<E> newList = new ArrayList<>(value);
        newList.addAll(items);
        set(newList);
    }

    /**
     * Adds all items from the specified array to the list.
     * Listeners are notified even when the array is empty.
     * 
     * @param items array of items to be added
     * @throws IllegalArgumentException if items is null
     */
    public void addAll(E[] items) {
        if (items == null) {
            throw new IllegalArgumentException("Items array cannot be null");
        }
        
        List<E> newList = new ArrayList<>(value);
        java.util.Collections.addAll(newList, items);
        set(newList);
    }

    /**
     * Removes the last item from the list.
     * Does nothing (and notifies nobody) when the list is empty.
     */
    public void removeLast() {
        if (value.isEmpty()) {
            return;
        }
        
        List<E> newList = new ArrayList<>(value);
        newList.remove(newList.size() - 1);
        set(newList);
    }

    /**
     * Clears all items from the list.
     * Always notifies, even when the list was already empty.
     */
    public void clear() {
        set(new ArrayList<>());
    }

    /**
     * Removes items from the list that match the specified predicate.
     * Notifies only when at least one item was removed.
     * 
     * @param filter predicate to remove items
     */
    public void removeIf(Predicate<E> filter) {
        List<E> newList = new ArrayList<>();
        boolean removed = false;
        
        for (E item : value) {
            if (filter.test(item)) {
                removed = true;
            } else {
                newList.add(item);
            }
        }
        
        if (removed) {
            set(newList);
        }
    }

    /**
     * Creates a reactive read-only view containing only items that match the predicate.
     * The filtered view is recalculated whenever this list changes.
     * It is lazy: it observes this list only while it has listeners, and it notifies them
     * only when the filtered result differs by content ({@code List.equals}).
     *
     * @param predicate condition used to retain items
     * @return a reactive filtered view of this list
     * @throws NullPointerException if {@code predicate} is null
     */
    public ReadableState<List<E>> filter(Predicate<? super E> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        return map(items -> items.stream().filter(predicate).toList());
    }

    /**
     * Removes the first occurrence of the specified item from the list.
     * Items are compared with {@code equals}; listeners are notified only on removal.
     * 
     * @param item item to be removed
     * @return true if the item was removed, false otherwise
     */
    public boolean remove(E item) {
        List<E> newList = new ArrayList<>(value);
        boolean removed = newList.remove(item);
        
        if (removed) {
            set(newList);
        }
        
        return removed;
    }

    /**
     * Removes all items from the list that are present in the specified collection.
     * 
     * @param items collection of items to be removed
     * @return true if the list changed as a result of this call
     * @throws IllegalArgumentException if items is null
     */
    public boolean removeAll(java.util.Collection<? extends E> items) {
        if (items == null) {
            throw new IllegalArgumentException("Items collection cannot be null");
        }
        
        List<E> newList = new ArrayList<>(value);
        boolean changed = newList.removeAll(items);
        
        if (changed) {
            set(newList);
        }
        
        return changed;
    }

    /**
     * Retains only the items in the list that are contained in the specified collection.
     * 
     * @param items collection of items to be retained
     * @return true if the list changed as a result of this call
     * @throws IllegalArgumentException if items is null
     */
    public boolean retainAll(java.util.Collection<? extends E> items) {
        if (items == null) {
            throw new IllegalArgumentException("Items collection cannot be null");
        }
        
        List<E> newList = new ArrayList<>(value);
        boolean changed = newList.retainAll(items);
        
        if (changed) {
            set(newList);
        }
        
        return changed;
    }

    /**
     * Replaces an item at a specific position in the list.
     * Always notifies, even when the new item equals the old one.
     * 
     * @param index index of the item to be replaced
     * @param newItem new item
     * @throws IndexOutOfBoundsException if the index is invalid
     */
    public void set(int index, E newItem) {
        if (index < 0 || index >= value.size()) {
            throw new IndexOutOfBoundsException("Index out of bounds: " + index);
        }
        
        List<E> newList = new ArrayList<>(value);
        newList.set(index, newItem);
        set(newList);
    }

    /**
     * Replaces the first occurrence of a specified item in the list.
     * Items are compared with {@code equals}; listeners are notified only when one is found.
     * 
     * @param oldItem item to be replaced
     * @param newItem new item
     * @return true if the item was found and replaced, false otherwise
     */
    public boolean replace(E oldItem, E newItem) {
        List<E> newList = new ArrayList<>(value);
        int index = newList.indexOf(oldItem);
        
        if (index != -1) {
            newList.set(index, newItem);
            set(newList);
            return true;
        }
        
        return false;
    }

    /**
     * Finds the index of an item in the list.
     * 
     * @param item item to be found
     * @return index of the item, or -1 if not found
     */
    public int indexOf(E item) {
        return value.indexOf(item);
    }

    /**
     * Checks if the list contains the specified item.
     * 
     * @param item item to check for presence
     * @return true if the list contains the item
     */
    public boolean contains(E item) {
        return value.contains(item);
    }

    /**
     * Checks if the list contains all items from the specified collection.
     * 
     * @param items collection of items to check for presence
     * @return true if the list contains all items
     * @throws IllegalArgumentException if items is null
     */
    public boolean containsAll(java.util.Collection<? extends E> items) {
        if (items == null) {
            throw new IllegalArgumentException("Items collection cannot be null");
        }
        return value.containsAll(items);
    }

    /**
     * Returns the number of items in the list.
     * 
     * @return the number of items in the list
     */
    public int size() {
        return value.size();
    }

    /**
     * Checks if the list is empty.
     * 
     * @return true if the list is empty
     */
    public boolean isEmpty() {
        return value.isEmpty();
    }

/**
     * Returns the item at the specified position in the list.
     * 
     * @param index index of the item to be returned
     * @return the item at the specified position
     * @throws IndexOutOfBoundsException if the index is out of range
     */
    public E get(int index) {
        return value.get(index);
    }

    /**
     * Updates the first item matching the predicate by applying the update function.
     * This is more efficient than remove-then-add for large lists.
     * Only the first match is updated. The list is copied and listeners are notified even if
     * {@code updater} returns the same (possibly mutated) instance, which is why
     * {@link #set(List)} compares references instead of content.
     * 
     * @param predicate to find the item to update
     * @param updater function that takes the old item and returns the updated item
     * @return true if an item was found and updated, false otherwise
     */
    public boolean updateIf(Predicate<E> predicate, java.util.function.Function<E, E> updater) {
        for (int i = 0; i < value.size(); i++) {
            E item = value.get(i);
            if (predicate.test(item)) {
                E updatedItem = updater.apply(item);
                List<E> newList = new ArrayList<>(value);
                newList.set(i, updatedItem);
                set(newList);
                return true;
            }
        }
        return false;
    }
}
