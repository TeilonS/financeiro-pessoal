package com.teilon.financeiro.repository;

import com.teilon.financeiro.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prova, contra um banco de verdade, que um usuário não alcança o registro de
 * outro pelas consultas que os services usam.
 *
 * <p>É a regra número um do projeto, e até aqui não havia teste nenhum: os
 * testes de service usam Mockito, que simula o repositório e por isso nunca
 * exercita a cláusula WHERE. Só com banco real a consulta é de fato executada.
 *
 * <p>Dois usuários, "dona" e "estranha", com dados inventados.
 */
@DataJpaTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:isolamento;DB_CLOSE_DELAY=-1"
})
@DisplayName("Isolamento entre usuários")
class IsolamentoEntreUsuariosTest {

    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private LancamentoRepository lancamentoRepository;
    @Autowired private CartaoCreditoRepository cartaoRepository;
    @Autowired private InvestimentoRepository investimentoRepository;
    @Autowired private RecorrenciaRepository recorrenciaRepository;

    private Usuario dona;
    private Usuario estranha;

    @BeforeEach
    void setUp() {
        dona = usuarioRepository.save(Usuario.builder()
                .nome("Fulana").email("fulana@exemplo.invalido").senha("x").build());
        estranha = usuarioRepository.save(Usuario.builder()
                .nome("Ciclana").email("ciclana@exemplo.invalido").senha("x").build());
    }

    private Categoria categoriaDe(Usuario u, String nome) {
        return categoriaRepository.save(Categoria.builder()
                .nome(nome).tipo(TipoTransacao.DESPESA).usuario(u).build());
    }

    // ---------------------------------------------------------------

    @Test
    void lancamentoDeUmaNaoEhAlcancadoPelaOutra() {
        var cat = categoriaDe(dona, "Mercado");
        var l = lancamentoRepository.save(Lancamento.builder()
                .descricao("Compra do mês").valor(new BigDecimal("230.00"))
                .data(LocalDate.of(2026, 12, 15)).tipo(TipoTransacao.DESPESA)
                .categoria(cat).usuario(dona).build());

        assertThat(lancamentoRepository.findByIdAndUsuario(l.getId(), dona)).isPresent();
        assertThat(lancamentoRepository.findByIdAndUsuario(l.getId(), estranha)).isEmpty();
    }

    @Test
    void categoriaDeUmaNaoEhAlcancadaPelaOutra() {
        var c = categoriaDe(dona, "Lazer");

        assertThat(categoriaRepository.findByIdAndUsuario(c.getId(), dona)).isPresent();
        assertThat(categoriaRepository.findByIdAndUsuario(c.getId(), estranha)).isEmpty();
    }

    @Test
    void cartaoDeUmaNaoEhAlcancadoPelaOutra() {
        var cartao = cartaoRepository.save(CartaoCredito.builder()
                .nome("Cartão da dona").limite(new BigDecimal("5000.00"))
                .diaVencimento(10).cor("#EF4444").usuario(dona).build());

        assertThat(cartaoRepository.findByIdAndUsuario(cartao.getId(), dona)).isPresent();
        assertThat(cartaoRepository.findByIdAndUsuario(cartao.getId(), estranha)).isEmpty();
    }

    @Test
    void investimentoDeUmaNaoEhAlcancadoPelaOutra() {
        var inv = investimentoRepository.save(Investimento.builder()
                .nome("Tesouro Selic").instituicao("Banco de Teste")
                .tipo(TipoInvestimento.RENDA_FIXA).usuario(dona).build());

        assertThat(investimentoRepository.findByIdAndUsuario(inv.getId(), dona)).isPresent();
        assertThat(investimentoRepository.findByIdAndUsuario(inv.getId(), estranha)).isEmpty();
    }

    @Test
    void recorrenciaDeUmaNaoEhAlcancadaPelaOutra() {
        var cat = categoriaDe(dona, "Casa");
        var r = recorrenciaRepository.save(Recorrencia.builder()
                .descricao("Aluguel").valor(new BigDecimal("1500.00"))
                .tipo(TipoTransacao.DESPESA).frequencia(FrequenciaRecorrencia.MENSAL)
                .diaReferencia(10).dataInicio(LocalDate.of(2026, 1, 1))
                .ativa(true).categoria(cat).usuario(dona).build());

        assertThat(recorrenciaRepository.findByIdAndUsuario(r.getId(), dona)).isPresent();
        assertThat(recorrenciaRepository.findByIdAndUsuario(r.getId(), estranha)).isEmpty();
    }

    // ---------------------------------------------------------------

    @Test
    void listagens_cadaUmaVeApenasOQueEhSeu() {
        var catDona = categoriaDe(dona, "Mercado");
        var catEstranha = categoriaDe(estranha, "Mercado");

        lancamentoRepository.save(Lancamento.builder()
                .descricao("Da dona").valor(new BigDecimal("10.00"))
                .data(LocalDate.of(2026, 12, 1)).tipo(TipoTransacao.DESPESA)
                .categoria(catDona).usuario(dona).build());
        lancamentoRepository.save(Lancamento.builder()
                .descricao("Da estranha").valor(new BigDecimal("20.00"))
                .data(LocalDate.of(2026, 12, 1)).tipo(TipoTransacao.DESPESA)
                .categoria(catEstranha).usuario(estranha).build());

        assertThat(lancamentoRepository.findAllByUsuarioAndMesAndAno(dona, 12, 2026))
                .extracting(Lancamento::getDescricao).containsExactly("Da dona");
        assertThat(lancamentoRepository.findAllByUsuarioAndMesAndAno(estranha, 12, 2026))
                .extracting(Lancamento::getDescricao).containsExactly("Da estranha");

        assertThat(categoriaRepository.findAllByUsuario(dona)).hasSize(1);
        assertThat(categoriaRepository.findAllByUsuario(estranha)).hasSize(1);
    }

    @Test
    void somaPorTipoNaoMisturaODinheiroDasDuas() {
        var catDona = categoriaDe(dona, "Mercado");
        var catEstranha = categoriaDe(estranha, "Mercado");

        lancamentoRepository.save(Lancamento.builder()
                .descricao("Da dona").valor(new BigDecimal("100.00"))
                .data(LocalDate.of(2026, 12, 10)).tipo(TipoTransacao.DESPESA)
                .categoria(catDona).usuario(dona).build());
        lancamentoRepository.save(Lancamento.builder()
                .descricao("Da estranha").valor(new BigDecimal("999.00"))
                .data(LocalDate.of(2026, 12, 10)).tipo(TipoTransacao.DESPESA)
                .categoria(catEstranha).usuario(estranha).build());

        assertThat(lancamentoRepository.sumPorTipoEPeriodo(dona, 12, 2026, TipoTransacao.DESPESA))
                .isEqualByComparingTo("100.00");
        assertThat(lancamentoRepository.sumPorTipoEPeriodo(estranha, 12, 2026, TipoTransacao.DESPESA))
                .isEqualByComparingTo("999.00");
    }

    @Test
    void idQueNaoExisteDevolveVazioParaQualquerUm() {
        assertThat(lancamentoRepository.findByIdAndUsuario(999_999L, dona)).isEmpty();
        assertThat(categoriaRepository.findByIdAndUsuario(999_999L, estranha)).isEmpty();
    }
}
