package megalodonte;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import megalodonte.base.components.Component;
import megalodonte.base.state.State;
import megalodonte.base.state.SubscriptionScope;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Os componentes são criados sem janela. */
class ShowTest {
    private final Node sim = new StackPane();
    private final Node nao = new StackPane();
    private int criadosSim;
    private int criadosNao;

    private Component sim() { criadosSim++; return Component.CreateFromJavaFxNode(sim); }
    private Component nao() { criadosNao++; return Component.CreateFromJavaFxNode(nao); }

    private static void assertVisivel(boolean visivel, Node node) {
        assertEquals(visivel, node.isVisible());
        assertEquals(visivel, node.isManaged());
    }

    @Test void cadaLadoSoECriadoQuandoApareceEDepoisEReaproveitado() {
        var condicao = new State<>(false);
        var show = Show.when(condicao, this::sim, this::nao);
        assertEquals(0, criadosSim);
        assertEquals(1, criadosNao);
        assertNull(show.trueContent());
        assertVisivel(true, nao);

        condicao.set(true);
        assertEquals(1, criadosSim);
        assertVisivel(true, sim);
        assertVisivel(false, nao);
        assertEquals(List.of(sim, nao), ((VBox) show.getJavaFxNode()).getChildren());

        condicao.set(false);
        condicao.set(true);
        assertEquals(1, criadosSim);
        assertEquals(1, criadosNao);
        assertVisivel(true, sim);
    }

    @Test void umLadoPodeLerValorQueSoExisteDepois() {
        var nome = new State<String>(null);
        var lido = new ArrayList<String>();
        Show.when(nome.map(valor -> valor != null), () -> { lido.add(nome.get().toUpperCase()); return sim(); });
        assertTrue(lido.isEmpty());
        nome.set("ada");
        assertEquals(List.of("ADA"), lido);
    }

    @Test void condicaoNulaContaComoFalsa() {
        Show.when(new State<Boolean>(null), this::sim, this::nao);
        assertEquals(0, criadosSim);
        assertVisivel(true, nao);
    }

    @Test void condicaoFixaCriaEMostraSoOLadoEscolhido() {
        var show = Show.when(false, this::sim, this::nao);
        assertEquals(0, criadosSim);
        assertVisivel(true, nao);
        assertEquals(1, ((VBox) show.getJavaFxNode()).getChildren().size());

        assertTrue(((VBox) Show.when(false, this::sim).getJavaFxNode()).getChildren().isEmpty());
        Show.when(true, this::sim);
        assertEquals(1, criadosSim);
    }

    @Test void inscricoesDoLadoCriadoDepoisTerminamComATela() {
        var condicao = new State<>(false);
        var texto = new State<>("a");
        var recebidos = new ArrayList<String>();
        var tela = SubscriptionScope.capture(() -> Show.when(condicao, () -> {
            texto.subscribe(recebidos::add);
            return sim();
        }));
        condicao.set(true);
        texto.set("b");
        assertEquals(List.of("a", "b"), recebidos);
        tela.scope().close();
        texto.set("c");
        assertEquals(List.of("a", "b"), recebidos);
    }
}
