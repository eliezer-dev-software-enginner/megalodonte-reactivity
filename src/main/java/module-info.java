/**
 * Desktop (JavaFX) reactivity helpers built on the core state API: computed states, list
 * states, list-to-component mapping and conditional rendering ({@code Show}).
 */
module megalodonte.reactivity.desktop {
    requires transitive megalodonte.base.desktop;

    requires transitive javafx.graphics;

    exports megalodonte;
    exports megalodonte.v2;
}
