package megalodonte;

import megalodonte.base.state.State;
import java.util.Arrays;
import java.util.List;

/**
 * Exemplo de uso do ForEachState
 * 
 * Este exemplo demonstra como usar o ForEachState para criar uma lista
 * de componentes UI que reagem a mudanças em um State&lt;List&lt;T&gt;&gt;
 *
 * <p>Console demonstration without JavaFX: each step replaces the list with a new one and
 * prints the components, showing that only positions whose item changed get a new component.
 */
public class ForEachStateExample {
    
    // Componente simples de exemplo
    /** Stand-in for a UI component: holds the text it would display. */
    public static class TextComponent {
        private String text;
        
        /**
         * Creates the component for one list item.
         *
         * @param text the item text
         */
        public TextComponent(String text) {
            this.text = text;
        }
        
        /**
         * Changes the text in place; {@code ForEachState} never calls it, it replaces components instead.
         *
         * @param text the new text
         */
        public void setText(String text) {
            this.text = text;
        }
        
        /**
         * Returns the displayed text.
         *
         * @return the text
         */
        public String getText() {
            return text;
        }
        
        /**
         * Debug form printed by the example.
         *
         * @return the text wrapped in {@code TextComponent{text='...'}}
         */
        @Override
        public String toString() {
            return "TextComponent{text='" + text + "'}";
        }
    }
    
    /**
     * Runs the demonstration: add, remove, rename and clear, printing the products and the
     * components after each step.
     *
     * @param args ignored
     */
    public static void main(String[] args) {
        // Estado que contém a lista de produtos
        State<List<String>> produtosState = State.of(Arrays.asList("Produto A", "Produto B"));
        
        // Cria o ForEachState que vai gerenciar os componentes
        ForEachState<String, TextComponent> forEachState = ForEachState.of(
            produtosState,
            produto -> new TextComponent(produto) // Factory function
        );
        
        // Mostra estado inicial
        System.out.println("Estado inicial:");
        System.out.println("Produtos: " + produtosState.get());
        System.out.println("Componentes: " + forEachState.getComponents());
        System.out.println();
        
        // Simula mudança: adiciona um novo produto
        System.out.println("Adicionando Produto C...");
        produtosState.set(Arrays.asList("Produto A", "Produto B", "Produto C"));
        System.out.println("Produtos: " + produtosState.get());
        System.out.println("Componentes: " + forEachState.getComponents());
        System.out.println();
        
        // Simula mudança: remove um produto
        System.out.println("Removendo Produto B...");
        produtosState.set(Arrays.asList("Produto A", "Produto C"));
        System.out.println("Produtos: " + produtosState.get());
        System.out.println("Componentes: " + forEachState.getComponents());
        System.out.println();
        
        // Simula mudança: altera um produto
        System.out.println("Alterando Produto A para Produto X...");
        produtosState.set(Arrays.asList("Produto X", "Produto C"));
        System.out.println("Produtos: " + produtosState.get());
        System.out.println("Componentes: " + forEachState.getComponents());
        System.out.println();
        
        // Simula mudança: lista vazia
        System.out.println("Limpando lista...");
        produtosState.set(Arrays.asList());
        System.out.println("Produtos: " + produtosState.get());
        System.out.println("Componentes: " + forEachState.getComponents());
        System.out.println();
    }
}