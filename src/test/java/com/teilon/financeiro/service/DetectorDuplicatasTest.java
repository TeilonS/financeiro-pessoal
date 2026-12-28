package com.teilon.financeiro.service;

import com.teilon.financeiro.model.Lancamento;
import com.teilon.financeiro.model.StatusTransacao;
import com.teilon.financeiro.model.TipoTransacao;
import com.teilon.financeiro.model.TransacaoPendente;
import com.teilon.financeiro.model.Usuario;
import com.teilon.financeiro.service.parser.TransacaoImportada;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DetectorDuplicatasTest {

    private DetectorDuplicatas detector;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        detector = new DetectorDuplicatas();
        usuario = Usuario.builder().id(1L).nome("Fulana").email("f@exemplo.invalido").senha("x").build();
    }

    // ---------- ajudantes ----------

    private TransacaoImportada importada(String descricao, String valor, String data, TipoTransacao tipo, String fitid) {
        return new TransacaoImportada(descricao, new BigDecimal(valor), LocalDate.parse(data), tipo, fitid);
    }

    private TransacaoPendente jaNoBanco(String descricao, String valor, String data, TipoTransacao tipo, String fitid) {
        return TransacaoPendente.builder()
                .descricao(descricao).valor(new BigDecimal(valor)).data(LocalDate.parse(data))
                .tipo(tipo).usuario(usuario).fitid(fitid)
                .status(StatusTransacao.PENDENTE).build();
    }

    private TransacaoPendente comoJaGravada(TransacaoImportada t) {
        return jaNoBanco(t.descricao(), t.valor().toPlainString(), t.data().toString(), t.tipo(), t.fitid());
    }

    // ---------- o defeito do item 1.4 ----------

    @Test
    void mesmoArquivoDuasVezesNaoCriaNadaNaSegunda() {
        List<TransacaoImportada> arquivo = List.of(
                importada("Padaria do Zé", "12.90", "2026-12-05", TipoTransacao.DESPESA, "FIT001"),
                importada("Salário", "5000.00", "2026-12-05", TipoTransacao.RECEITA, "FIT002"));

        var primeira = detector.separar(arquivo, List.of());
        assertThat(primeira.novas()).hasSize(2);
        assertThat(primeira.duplicadas()).isEmpty();

        var jaGravadas = primeira.novas().stream().map(this::comoJaGravada).toList();

        var segunda = detector.separar(arquivo, jaGravadas);
        assertThat(segunda.novas()).isEmpty();
        assertThat(segunda.duplicadas()).hasSize(2);
    }

    @Test
    void periodosQueSeCruzamTrazemSoOQueFalta() {
        var dia05 = importada("Padaria do Zé", "12.90", "2026-12-05", TipoTransacao.DESPESA, "FIT001");
        var dia10 = importada("Farmácia", "48.70", "2026-12-10", TipoTransacao.DESPESA, "FIT002");
        var dia15 = importada("Mercado", "230.00", "2026-12-15", TipoTransacao.DESPESA, "FIT003");

        var jaGravadas = List.of(comoJaGravada(dia05), comoJaGravada(dia10));

        var r = detector.separar(List.of(dia05, dia10, dia15), jaGravadas);

        assertThat(r.novas()).extracting(TransacaoImportada::descricao).containsExactly("Mercado");
        assertThat(r.duplicadas()).hasSize(2);
    }

    @Test
    void duasComprasIguaisNoMesmoDiaContinuamSendoDuas() {
        var cafe = importada("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, null);

        var r = detector.separar(List.of(cafe, cafe), List.of());

        assertThat(r.novas()).hasSize(2);
        assertThat(r.duplicadas()).isEmpty();
    }

    @Test
    void arquivoTrazDuasEBancoTemUmaEntraUma() {
        var cafe = importada("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, null);

        var r = detector.separar(List.of(cafe, cafe), List.of(comoJaGravada(cafe)));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).hasSize(1);
    }

    @Test
    void duasComprasIguaisComFitidDiferenteSaoTransacoesDistintas() {
        // O banco afirma que são duas: mesma loja, mesmo valor, mesmo dia, ids diferentes.
        var primeira = importada("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, "FIT001");
        var segunda = importada("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, "FIT002");

        var r = detector.separar(List.of(primeira, segunda), List.of(comoJaGravada(primeira)));

        assertThat(r.novas()).extracting(TransacaoImportada::fitid).containsExactly("FIT002");
        assertThat(r.duplicadas()).hasSize(1);
    }

    @Test
    void importadoAntesDaColunaExistirEhReconhecidoPelaChaveNatural() {
        // Registro antigo, gravado sem FITID. O mesmo OFX reimportado agora traz FITID.
        var antigo = jaNoBanco("Padaria do Zé", "12.90", "2026-12-05", TipoTransacao.DESPESA, null);
        var doArquivo = importada("Padaria do Zé", "12.90", "2026-12-05", TipoTransacao.DESPESA, "FIT001");

        var r = detector.separar(List.of(doArquivo), List.of(antigo));

        assertThat(r.novas()).isEmpty();
        assertThat(r.duplicadas()).hasSize(1);
    }

    @Test
    void mesmoFitidComDataOuValorDiferenteNaoEhDuplicata() {
        // FITID pode se repetir entre bancos diferentes.
        var noBanco = jaNoBanco("Compra", "50.00", "2026-12-05", TipoTransacao.DESPESA, "0001");
        var deOutroBanco = importada("Outra compra", "80.00", "2026-12-09", TipoTransacao.DESPESA, "0001");

        var r = detector.separar(List.of(deOutroBanco), List.of(noBanco));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).isEmpty();
    }

    // ---------- dado chato ----------

    // ---------- achados da revisão: o que NÃO pode contar como já importada ----------

    @Test
    void transacaoIgnoradaPodeVoltarNaReimportacao() {
        // Não existe "desfazer ignorar" na tela. Reimportar é o único caminho de volta.
        var ignorada = jaNoBanco("Farmácia", "48.70", "2026-12-10", TipoTransacao.DESPESA, "FIT001");
        ignorada.setStatus(StatusTransacao.IGNORADA);
        var doArquivo = importada("Farmácia", "48.70", "2026-12-10", TipoTransacao.DESPESA, "FIT001");

        var r = detector.separar(List.of(doArquivo), List.of(ignorada));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).isEmpty();
    }

    @Test
    void confirmadaCujoLancamentoFoiApagadoPodeVoltar() {
        // Apagar o lançamento desfaz o vínculo e deixa a pendente órfã como CONFIRMADA.
        // Apagar foi decisão do usuário: reimportar tem de conseguir trazer de volta.
        var orfa = jaNoBanco("Mercado", "230.00", "2026-12-15", TipoTransacao.DESPESA, "FIT001");
        orfa.setStatus(StatusTransacao.CONFIRMADA);
        orfa.setLancamento(null);
        var doArquivo = importada("Mercado", "230.00", "2026-12-15", TipoTransacao.DESPESA, "FIT001");

        var r = detector.separar(List.of(doArquivo), List.of(orfa));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).isEmpty();
    }

    @Test
    void confirmadaComLancamentoVivoSegueBloqueando() {
        var viva = jaNoBanco("Mercado", "230.00", "2026-12-15", TipoTransacao.DESPESA, "FIT001");
        viva.setStatus(StatusTransacao.CONFIRMADA);
        viva.setLancamento(Lancamento.builder().id(7L).build());
        var doArquivo = importada("Mercado", "230.00", "2026-12-15", TipoTransacao.DESPESA, "FIT001");

        var r = detector.separar(List.of(doArquivo), List.of(viva));

        assertThat(r.novas()).isEmpty();
        assertThat(r.duplicadas()).hasSize(1);
    }

    @Test
    void umaLinhaDoBancoNaoAbsorveDuasTransacoesDoArquivo() {
        // OFX em que um bloco vem sem FITID. A linha do banco casa pelo FITID com a
        // primeira; a segunda não pode casar com a mesma linha pela chave natural.
        var noBanco = jaNoBanco("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, "FIT001");
        var comFitid = importada("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, "FIT001");
        var semFitid = importada("Café", "7.50", "2026-12-05", TipoTransacao.DESPESA, null);

        var r = detector.separar(List.of(comFitid, semFitid), List.of(noBanco));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).hasSize(1);
    }

    @Test
    void duplicadasTrazemAsTransacoesPuladasParaMostrarAoUsuario() {
        var t = importada("Padaria do Zé", "12.90", "2026-12-05", TipoTransacao.DESPESA, "FIT001");

        var r = detector.separar(List.of(t), List.of(comoJaGravada(t)));

        assertThat(r.duplicadas()).extracting(TransacaoImportada::descricao).containsExactly("Padaria do Zé");
    }

    @Test
    void arquivoVazioNaoQuebra() {
        assertThat(detector.separar(List.of(), List.of()).novas()).isEmpty();
        assertThat(detector.separar(null, List.of()).duplicadas()).isEmpty();
    }

    @Test
    void bancoVazioAceitaTudo() {
        var t = importada("Mercado", "230.00", "2026-12-15", TipoTransacao.DESPESA, "FIT001");
        assertThat(detector.separar(List.of(t), null).novas()).hasSize(1);
    }

    @Test
    void valorComZeroAMaisEhOMesmoDinheiro() {
        var noBanco = jaNoBanco("Mercado", "230.5", "2026-12-15", TipoTransacao.DESPESA, null);
        var doArquivo = importada("Mercado", "230.50", "2026-12-15", TipoTransacao.DESPESA, null);

        assertThat(detector.separar(List.of(doArquivo), List.of(noBanco)).duplicadas()).hasSize(1);
    }

    @Test
    void descricaoComEspacoOuCaixaDiferenteEhAMesma() {
        var noBanco = jaNoBanco("Padaria do Zé", "12.90", "2026-12-05", TipoTransacao.DESPESA, null);
        var doArquivo = importada("  PADARIA  DO  ZÉ ", "12.90", "2026-12-05", TipoTransacao.DESPESA, null);

        assertThat(detector.separar(List.of(doArquivo), List.of(noBanco)).duplicadas()).hasSize(1);
    }

    @Test
    void mesmoValorEDataMasTipoDiferenteNaoEhDuplicata() {
        // Pix de 100 enviado e Pix de 100 recebido no mesmo dia são dois lançamentos.
        var saida = jaNoBanco("Pix", "100.00", "2026-12-05", TipoTransacao.DESPESA, null);
        var entrada = importada("Pix", "100.00", "2026-12-05", TipoTransacao.RECEITA, null);

        var r = detector.separar(List.of(entrada), List.of(saida));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).isEmpty();
    }

    @Test
    void viradaDeAnoNaoConfundeDezembroComJaneiro() {
        var dezembro = jaNoBanco("Assinatura", "39.90", "2026-12-31", TipoTransacao.DESPESA, null);
        var janeiro = importada("Assinatura", "39.90", "2027-01-31", TipoTransacao.DESPESA, null);

        var r = detector.separar(List.of(janeiro), List.of(dezembro));

        assertThat(r.novas()).hasSize(1);
        assertThat(r.duplicadas()).isEmpty();
    }
}
