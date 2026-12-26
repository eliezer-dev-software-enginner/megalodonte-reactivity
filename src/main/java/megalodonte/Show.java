package megalodonte;

import javafx.animation.Animation;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import megalodonte.base.state.ReadableState;
import megalodonte.base.components.Component;
import megalodonte.base.state.State;

import java.util.function.Supplier;

/**
 * Conditional rendering component.
 * Shows or hides a component based on reactive state.
 *
 * <p>Both branches are built once, when the {@code Show} is created, and stay in the scene
 * graph inside a {@link VBox}; a change of the condition only toggles {@code visible} and
 * {@code managed}, so the hidden branch takes no layout space but keeps its state (typed
 * text, scroll position, subscriptions). By default the box is exactly as tall as the
 * visible branch; see {@link #fillHeight()}.
 *
 * <p>The condition is subscribed in the constructor and never unsubscribed by this class.
 * When it is created during a screen render, the render's {@code SubscriptionScope} removes
 * the listener when that render is discarded; otherwise the listener lives as long as the
 * condition state. The listener runs on the thread that sets the condition, so change it on
 * the JavaFX Application Thread. A {@code null} condition value throws
 * {@link NullPointerException} (it is unboxed to {@code boolean}).
 */
public final class Show extends Component implements megalodonte.contracts.ConditionalContent<Component> {
    private final ReadableState<Boolean> condition;
    private Component trueChild;
    private Component falseChild; // null no modo single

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
     * @return the true branch; for the boolean factories, the only branch that was built
     */
    @Override public Component trueContent() { return trueChild; }

    /**
     * The branch shown while the condition is false.
     *
     * @return the false branch, or empty in single mode and for the boolean factories
     */
    @Override public java.util.Optional<Component> falseContent() {
        return java.util.Optional.ofNullable(falseChild);
    }

    /**
     *
     * Adds the branch nodes to the box, applies the current condition without animation and
     * subscribes to later changes (the subscription applies the current value once more, which
     * is harmless).
     *
     * @param condition  drives which branch is visible; its value must not be null
     * @param trueChild  branch shown while the condition is true
     * @param falseChild branch shown while it is false, or {@code null} to show nothing
     */
    @Deprecated
    private Show(ReadableState<Boolean> condition,
                 Component trueChild,
                 Component falseChild) {
        super(new VBox());
        this.condition = condition;
        this.trueChild = trueChild;
        this.falseChild = falseChild;

        VBox box = (VBox) node;
        // 1. "Camisa de força" vertical: Força a VBox a ter EXATAMENTE a altura do filho visível
        box.setMinHeight(Region.USE_PREF_SIZE);
        box.setMaxHeight(Region.USE_PREF_SIZE);

        // 2. Garante que se o pai for outra VBox, ele nunca vai esticar este componente verticalmente
        VBox.setVgrow(box, Priority.NEVER);

        if (falseChild != null) {
            box.getChildren().addAll(trueChild.getJavaFxNode(), falseChild.getJavaFxNode());
        } else {
            box.getChildren().add(trueChild.getJavaFxNode());
        }

        applyVisibility(condition.get());
        condition.subscribe(this::applyVisibility);
    }

    //v2
    private Show(ReadableState<Boolean> condition,
                 Supplier<Component> childFactory,
                 Supplier<Component> falseChildFactory) {
        super(new VBox());
        this.condition = condition;

        VBox box = (VBox) node;
        // 1. "Camisa de força" vertical: Força a VBox a ter EXATAMENTE a altura do filho visível
        box.setMinHeight(Region.USE_PREF_SIZE);
        box.setMaxHeight(Region.USE_PREF_SIZE);

        // 2. Garante que se o pai for outra VBox, ele nunca vai esticar este componente verticalmente
        VBox.setVgrow(box, Priority.NEVER);

        //adiciona já na inicialização se houver como né(se a condição já for verdadeira)
        if(condition().get()){//só invoca o componente filho se a condição for true (lazy)
            this.trueChild = childFactory.get();
            if (falseChildFactory != null) {
                this.falseChild = falseChildFactory.get();
                box.getChildren().addAll(trueChild.getJavaFxNode(), falseChild.getJavaFxNode());
            } else {
                box.getChildren().add(trueChild.getJavaFxNode());
            }
        }
        applyVisibility_v2(condition.get());

        condition.subscribe(newCondition-> {
            if(newCondition){
                this.trueChild = childFactory.get();//lazy
                if (falseChildFactory != null) {
                    this.falseChild = falseChildFactory.get();
                    box.getChildren().addAll(trueChild.getJavaFxNode(), falseChild.getJavaFxNode());
                } else {
                    box.getChildren().add(trueChild.getJavaFxNode());
                }
            }
            applyVisibility_v2(newCondition);
        });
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
     * Shows the branch that matches the condition and hides the other.
     *
     * @param value the condition value
     */
    @Deprecated
    private void applyVisibility(boolean value) {
        applyTo(trueChild, value);
        if (falseChild != null) applyTo(falseChild, !value);
    }

    //v2
    private void applyVisibility_v2(boolean value) {
        if(trueChild!=null){
            applyTo(trueChild, value);
            if (falseChild != null) applyTo(falseChild, !value);
        }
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
     * Shows one child while the condition is true and nothing while it is false. The child is
     * built immediately, even if the condition starts false.
     *
     * @param condition    reactive condition; its value must not be null
     * @param childFactory builds the child once
     * @return the conditional component
     */
    public static Show when(ReadableState<Boolean> condition,
                            Supplier<Component> childFactory) {
        return new Show(condition, childFactory, null);
    }

    // Factory: modo ternário (alterna entre dois filhos)
    /**
     * Switches between two children as the condition changes. Both children are built
     * immediately and kept alive; only their visibility changes.
     *
     * @param condition    reactive condition; its value must not be null
     * @param trueFactory  builds the child shown while true
     * @param falseFactory builds the child shown while false
     * @return the conditional component
     */
    public static Show when(ReadableState<Boolean> condition,
                            Supplier<Component> trueFactory,
                            Supplier<Component> falseFactory) {
        return new Show(condition, trueFactory.get(), falseFactory.get());
    }

    // Factory: modo single, condição não-reativa (boolean puro)


    // Factory: modo single, condição não-reativa (boolean puro)
    /**
     * Non-reactive single mode: builds the child only when {@code condition} is true,
     * otherwise an empty placeholder that takes no space. The result never changes; use the
     * {@link ReadableState} overload for a condition that changes at runtime.
     *
     * @param condition    fixed condition
     * @param childFactory builds the child; not called when {@code condition} is false
     * @return the conditional component
     */
    public static Show when(boolean condition, Supplier<Component> childFactory) {
        // Se for verdadeiro, pega o filho. Se for falso, cria um nó invisível e desativado de fato.
        Component child = condition ? childFactory.get() : empty();
        return new Show(new State<>(condition), child, null);
    }

    // Factory: modo ternário, condição não-reativa (boolean puro)
    /**
     * Non-reactive two-way choice: builds only the selected child. The result is in single
     * mode, so {@link #falseContent()} is empty and {@link #trueContent()} returns the selected
     * child even when {@code condition} is false. Because the stored condition is still
     * {@code condition}, a {@code false} condition hides that child: as written,
     * {@code when(false, a, b)} builds {@code b} but displays nothing.
     *
     * @param condition    fixed condition
     * @param trueFactory  builds the child used when true; not called when false
     * @param falseFactory builds the child used when false; not called when true
     * @return the conditional component
     */
    public static Show when(boolean condition,
                            Supplier<Component> trueFactory,
                            Supplier<Component> falseFactory) {
        // Evita instanciar o factory que nunca será usado!
        Component selectedChild = condition ? trueFactory.get() : falseFactory.get();
        return new Show(new State<>(condition), selectedChild, null);
    }

    // Ajuste no método empty para garantir que ele ocupe ZERO espaço de layout de forma segura
    /**
     * Builds an invisible, unmanaged placeholder with zero minimum and maximum size, used
     * as the child when a non-reactive condition is false.
     *
     * @return the placeholder component
     */
    private static Component empty() {
        VBox emptyBox = new VBox();
        emptyBox.setManaged(false);
        emptyBox.setVisible(false);
        emptyBox.setMinHeight(0);
        emptyBox.setMinWidth(0);
        emptyBox.setMaxHeight(0);
        emptyBox.setMaxWidth(0);
        return Component.CreateFromJavaFxNode(emptyBox);
    }

}
