package megalodonte;

import javafx.animation.Animation;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import megalodonte.base.state.ReadableState;
import megalodonte.base.components.Component;
import megalodonte.base.state.State;
import megalodonte.base.state.SubscriptionScope;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Conditional rendering component.
 * Shows or hides a component based on reactive state.
 *
 * <p>Each branch is built once, the first time the condition selects it, so its factory may read
 * values that only exist by then. From then on it stays in the scene graph inside a
 * {@link VBox}; a change of the condition only toggles {@code visible} and
 * {@code managed}, so the hidden branch takes no layout space but keeps its state (typed
 * text, scroll position, subscriptions). By default the box is exactly as tall as the
 * visible branch; see {@link #fillHeight()}.
 *
 * <p>The condition is subscribed in the constructor and never unsubscribed by this class.
 * When it is created during a screen render, the render's {@code SubscriptionScope} removes
 * the listener when that render is discarded; otherwise the listener lives as long as the
 * condition state. The listener runs on the thread that sets the condition, so change it on
 * the JavaFX Application Thread. A {@code null} condition value counts as false.
 */
public final class Show extends Component implements megalodonte.contracts.ConditionalContent<Component> {
    private final ReadableState<Boolean> condition;
    private final Supplier<Component> trueFactory;
    private final Supplier<Component> falseFactory; // null no modo single
    private Component trueChild; // null até a condição ser verdadeira pela primeira vez
    private Component falseChild; // null no modo single ou até ser necessário
    private final List<SubscriptionScope> branchScopes = new ArrayList<>();

    private Transition transition; // null = sem animação

    /**
     * The condition that selects the visible branch.
     *
     * @return the reactive condition (a constant state for the boolean factories)
     */
    @Override public ReadableState<Boolean> condition() { return condition; }

    /**
     * The branch shown while the condition is true.
     *
     * @return the true branch, or {@code null} while it was never needed
     */
    @Override public Component trueContent() { return trueChild; }

    /**
     * The branch shown while the condition is false.
     *
     * @return the false branch, or empty in single mode and while it was never needed
     */
    @Override public java.util.Optional<Component> falseContent() {
        return java.util.Optional.ofNullable(falseChild);
    }

    /**
     * Builds the branch selected now, without animation, and subscribes to later changes (the
     * subscription applies the current value once more, which is harmless).
     *
     * @param condition    drives which branch is visible
     * @param trueFactory  builds the branch shown while the condition is true
     * @param falseFactory builds the branch shown while it is false, or {@code null} to show nothing
     */
    private Show(ReadableState<Boolean> condition,
                 Supplier<Component> trueFactory,
                 Supplier<Component> falseFactory) {
        super(new VBox());
        this.condition = condition;
        this.trueFactory = trueFactory;
        this.falseFactory = falseFactory;

        VBox box = (VBox) node;
        // 1. "Camisa de força" vertical: Força a VBox a ter EXATAMENTE a altura do filho visível
        box.setMinHeight(Region.USE_PREF_SIZE);
        box.setMaxHeight(Region.USE_PREF_SIZE);

        // 2. Garante que se o pai for outra VBox, ele nunca vai esticar este componente verticalmente
        VBox.setVgrow(box, Priority.NEVER);

        // Uma ramificação criada depois da renderização fica fora do escopo dela: sem isto, as
        // inscrições dessa ramificação continuariam vivas depois de a tela fechar.
        SubscriptionScope.onClose(() -> branchScopes.forEach(SubscriptionScope::close));

        update(condition.get());
        condition.subscribe(this::update);
    }

    /**
     * Builds the selected branch if this is the first time it is needed and shows it. Nodes
     * already in the box are not moved, so a branch keeps focus and scroll position.
     *
     * @param value the condition value; {@code null} counts as false
     */
    private void update(Boolean value) {
        boolean current = Boolean.TRUE.equals(value);
        VBox box = (VBox) node;
        if (current && trueChild == null) {
            trueChild = build(trueFactory);
            box.getChildren().add(0, trueChild.getJavaFxNode());
        }
        if (!current && falseFactory != null && falseChild == null) {
            falseChild = build(falseFactory);
            box.getChildren().add(falseChild.getJavaFxNode());
        }
        if (trueChild != null) applyTo(trueChild, current);
        if (falseChild != null) applyTo(falseChild, !current);
    }

    private Component build(Supplier<Component> factory) {
        var captured = SubscriptionScope.capture(factory);
        branchScopes.add(captured.scope());
        return captured.value();
    }

    // Fluent — encadeia após o when()
    /**
     * Animates later visibility changes. The initial state was already applied without
     * animation by the factory. An entering branch is shown at once and then animated; an
     * exiting branch is hidden when its animation finishes, so during the animation both
     * branches may take layout space.
     *
     * @param transition creates the enter/exit animation, or {@code null} to switch instantly again
     * @return this component, for chaining
     */
    public Show withTransition(Transition transition) {
        this.transition = transition;
        return this;
    }

    /**
     * Deixa este Show esticar verticalmente se o pai (uma VBox) oferecer mais
     * espaço, em vez de travar na altura preferida do filho visível (o padrão do
     * construtor, ver acima). Necessário quando o próprio filho visível precisa
     * de altura real pra funcionar — por exemplo um {@code Scroll} lá dentro, que
     * só rola de verdade se receber uma altura delimitada pra se conter.
     *
     * <p>Lets this {@code Show} grow and shrink with the space its parent {@code VBox} offers
     * instead of being pinned to the visible child's preferred height; needed when that child
     * is, for example, a scroll area that only scrolls within a bounded height.
     *
     * @return this component, for chaining
     */
    public Show fillHeight() {
        VBox box = (VBox) node;
        // Desfaz TAMBÉM o minHeight(USE_PREF_SIZE) do construtor, não só o max -
        // sem isso este Show nunca poderia ficar menor que a altura preferida do
        // filho visível (ex.: uma lista inteira sem cortar dentro de um Scroll),
        // o que forçaria toda a árvore acima a crescer além do espaço real da
        // janela em vez de dar ao filho uma altura delimitada pra rolar dentro.
        box.setMinHeight(Region.USE_COMPUTED_SIZE);
        box.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(box, Priority.ALWAYS);
        return this;
    }

    /**
     * Shows or hides one branch, with the transition when one is set. A transition that
     * returns {@code null} for an exit leaves the branch visible, because hiding only happens
     * when the exit animation finishes.
     *
     * @param c        the branch to update
     * @param entering {@code true} to show it, {@code false} to hide it
     */
    private void applyTo(Component c, boolean entering) {
        if (transition == null) {
            c.getJavaFxNode().setVisible(entering);
            c.getJavaFxNode().setManaged(entering);
            return;
        }
        if (entering) {
            c.getJavaFxNode().setVisible(true);
            c.getJavaFxNode().setManaged(true);
        }
        Animation anim = transition.play(c, entering);
        if (anim != null) {
            if (!entering) {
                anim.setOnFinished(e -> {
                    c.getJavaFxNode().setVisible(false);
                    c.getJavaFxNode().setManaged(false);
                });
            }
            anim.play();
        }
    }

    // Factory: modo single (esconde/mostra um único filho)
    /**
     * Shows one child while the condition is true and nothing while it is false.
     *
     * @param condition    reactive condition
     * @param childFactory builds the child once, the first time the condition is true
     * @return the conditional component
     */
    public static Show when(ReadableState<Boolean> condition,
                            Supplier<Component> childFactory) {
        return new Show(condition, childFactory, null);
    }

    // Factory: modo ternário (alterna entre dois filhos)
    /**
     * Switches between two children as the condition changes. Each child is built once, the
     * first time it is needed, and then kept alive; only the visibility changes.
     *
     * @param condition    reactive condition
     * @param trueFactory  builds the child shown while true
     * @param falseFactory builds the child shown while false
     * @return the conditional component
     */
    public static Show when(ReadableState<Boolean> condition,
                            Supplier<Component> trueFactory,
                            Supplier<Component> falseFactory) {
        return new Show(condition, trueFactory, falseFactory);
    }

    // Factory: modo single, condição não-reativa (boolean puro)
    /**
     * Non-reactive single mode: builds the child only when {@code condition} is true,
     * otherwise takes no space. The result never changes; use the {@link ReadableState}
     * overload for a condition that changes at runtime.
     *
     * @param condition    fixed condition
     * @param childFactory builds the child; not called when {@code condition} is false
     * @return the conditional component
     */
    public static Show when(boolean condition, Supplier<Component> childFactory) {
        return when(new State<>(condition), childFactory);
    }

    // Factory: modo ternário, condição não-reativa (boolean puro)
    /**
     * Non-reactive two-way choice: builds and shows only the selected child.
     *
     * @param condition    fixed condition
     * @param trueFactory  builds the child used when true; not called when false
     * @param falseFactory builds the child used when false; not called when true
     * @return the conditional component
     */
    public static Show when(boolean condition,
                            Supplier<Component> trueFactory,
                            Supplier<Component> falseFactory) {
        return when(new State<>(condition), trueFactory, falseFactory);
    }
}
