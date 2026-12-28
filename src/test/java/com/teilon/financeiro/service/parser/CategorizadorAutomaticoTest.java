package com.teilon.financeiro.service.parser;

import com.teilon.financeiro.model.Categoria;
import com.teilon.financeiro.model.RegraCategorizacao;
import com.teilon.financeiro.model.TipoTransacao;
import com.teilon.financeiro.model.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CategorizadorAutomaticoTest {

    private CategorizadorAutomatico categorizador;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        categorizador = new CategorizadorAutomatico();
        usuario = Usuario.builder().id(1L).nome("Fulana").email("f@exemplo.invalido").senha("x").build();
    }

    private Categoria categoria(Long id, String nome, TipoTransacao tipo) {
        return Categoria.builder().id(id).nome(nome).tipo(tipo).usuario(usuario).build();
    }

    private RegraCategorizacao regra(String chave, Categoria categoria) {
        return RegraCategorizacao.builder().chave(chave).categoria(categoria).usuario(usuario).build();
    }

    // ---------- o defeito do item 3.5 ----------

    @Test
    void regraAprendidaNaoAtravessaDespesaParaReceita() {
        // Cenário do plano: regra "pix" aprendida apontando para Lazer (despesa).
        // "Pix recebido de Fulano" é receita e tem de ir para revisão, não para Lazer.
        var lazer = categoria(1L, "Lazer", TipoTransacao.DESPESA);
        var regras = List.of(regra("pix recebido de fulano", lazer));

        var sugerida = categorizador.sugerir("Pix recebido de Fulano", TipoTransacao.RECEITA,
                List.of(lazer), regras);

        assertThat(sugerida).isEmpty();
    }

    @Test
    void regraAprendidaValeQuandoOTipoBate() {
        var lazer = categoria(1L, "Lazer", TipoTransacao.DESPESA);
        var regras = List.of(regra("cinema do shopping", lazer));

        var sugerida = categorizador.sugerir("Cinema do Shopping", TipoTransacao.DESPESA,
                List.of(lazer), regras);

        assertThat(sugerida).contains(lazer);
    }

    @Test
    void chaveAprendidaCurtaDemaisNaoCategoriza() {
        // "pix" tem 3 letras e aparece em transação de tudo quanto é natureza.
        var lazer = categoria(1L, "Lazer", TipoTransacao.DESPESA);
        var regras = List.of(regra("pix", lazer));

        var sugerida = categorizador.sugerir("Pix para a padaria", TipoTransacao.DESPESA,
                List.of(lazer), regras);

        assertThat(sugerida).isEmpty();
    }

    @Test
    void palavraChaveGenericaNaoCaiEmCategoriaDeOutroTipo() {
        // "mercado" é palavra-chave de despesa. Se o usuário só tem a categoria
        // Mercado como RECEITA, uma despesa não pode ser jogada lá.
        var mercadoReceita = categoria(1L, "Mercado", TipoTransacao.RECEITA);

        var sugerida = categorizador.sugerir("Compra no mercado", TipoTransacao.DESPESA,
                List.of(mercadoReceita), List.of());

        assertThat(sugerida).isEmpty();
    }

    @Test
    void palavraChaveGenericaCategorizaQuandoOTipoBate() {
        var mercado = categoria(1L, "Mercado", TipoTransacao.DESPESA);

        var sugerida = categorizador.sugerir("Compra no mercado", TipoTransacao.DESPESA,
                List.of(mercado), List.of());

        assertThat(sugerida).contains(mercado);
    }

    // ---------- dado chato ----------

    @Test
    void descricaoNulaNaoQuebra() {
        assertThat(categorizador.sugerir(null, TipoTransacao.DESPESA, List.of(), List.of())).isEmpty();
    }

    @Test
    void semCategoriaNaoSugereNada() {
        assertThat(categorizador.sugerir("Compra no mercado", TipoTransacao.DESPESA, List.of(), List.of()))
                .isEmpty();
        assertThat(categorizador.sugerir("Compra no mercado", TipoTransacao.DESPESA, null, null))
                .isEmpty();
    }

    @Test
    void acentoNaDescricaoNaoAtrapalha() {
        var saude = categoria(1L, "Saúde", TipoTransacao.DESPESA);

        var sugerida = categorizador.sugerir("FARMÁCIA SÃO JOÃO", TipoTransacao.DESPESA,
                List.of(saude), List.of());

        assertThat(sugerida).contains(saude);
    }

    @Test
    void transferenciaEntreContasProprias() {
        assertThat(categorizador.ehPossivelTransferencia("Transferencia entre contas")).isTrue();
        assertThat(categorizador.ehPossivelTransferencia("Compra na padaria")).isFalse();
    }
}
