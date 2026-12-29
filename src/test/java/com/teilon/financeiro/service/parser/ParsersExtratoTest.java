package com.teilon.financeiro.service.parser;

import com.teilon.financeiro.model.TipoTransacao;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes dos leitores de extrato com arquivos de verdade, não com mock.
 *
 * <p>Os sete leitores não tinham nenhum teste. É o lugar do projeto onde um erro
 * entra calado: um separador mal detectado ou uma vírgula lida como ponto vira
 * lançamento com valor errado, e ninguém percebe até conferir o saldo.
 *
 * <p>Todos os dados são inventados.
 */
class ParsersExtratoTest {

    private MockMultipartFile arquivo(String conteudo, Charset charset) {
        return new MockMultipartFile("arquivo", "extrato.txt", "text/plain", conteudo.getBytes(charset));
    }

    private MockMultipartFile arquivo(String conteudo) {
        return arquivo(conteudo, StandardCharsets.UTF_8);
    }

    // =====================================================================
    @Nested
    @DisplayName("OFX")
    class Ofx {

        private final OfxParser parser = new OfxParser();

        private String ofx(String blocos) {
            return """
                   OFXHEADER:100
                   DATA:OFXSGML
                   VERSION:102

                   <OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><BANKTRANLIST>
                   """ + blocos + """
                   </BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
                   """;
        }

        @Test
        void debitoViraDespesaComValorPositivo() throws IOException {
            var r = parser.parse(arquivo(ofx("""
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261205<TRNAMT>-12.90<FITID>A1<MEMO>Padaria
                    </STMTTRN>
                    """)));

            assertThat(r).hasSize(1);
            assertThat(r.get(0).tipo()).isEqualTo(TipoTransacao.DESPESA);
            assertThat(r.get(0).valor()).isEqualByComparingTo("12.90");
            assertThat(r.get(0).data()).isEqualTo(LocalDate.of(2026, 12, 5));
            assertThat(r.get(0).descricao()).isEqualTo("Padaria");
        }

        @Test
        void creditoViraReceita() throws IOException {
            var r = parser.parse(arquivo(ofx("""
                    <STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20261205<TRNAMT>5000.00<FITID>A2<MEMO>Salario
                    </STMTTRN>
                    """)));

            assertThat(r.get(0).tipo()).isEqualTo(TipoTransacao.RECEITA);
            assertThat(r.get(0).valor()).isEqualByComparingTo("5000.00");
        }

        @Test
        void dataComHoraEFusoUsaApenasOsOitoPrimeirosDigitos() throws IOException {
            var r = parser.parse(arquivo(ofx("""
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261231120000[-3:BRT]<TRNAMT>-50.00<FITID>A3<MEMO>Virada
                    </STMTTRN>
                    """)));

            assertThat(r.get(0).data()).isEqualTo(LocalDate.of(2026, 12, 31));
        }

        @Test
        void blocoSemMemoGanhaDescricaoPadrao() throws IOException {
            var r = parser.parse(arquivo(ofx("""
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261205<TRNAMT>-9.90<FITID>A4
                    </STMTTRN>
                    """)));

            assertThat(r.get(0).descricao()).isEqualTo("Transação importada");
        }

        @Test
        void blocoSemValorOuSemDataEhDescartadoSemDerrubarOsOutros() throws IOException {
            var r = parser.parse(arquivo(ofx("""
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261205<MEMO>Sem valor
                    </STMTTRN>
                    <STMTTRN><TRNTYPE>DEBIT<TRNAMT>-10.00<MEMO>Sem data
                    </STMTTRN>
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261206<TRNAMT>-33.00<MEMO>Boa
                    </STMTTRN>
                    """)));

            assertThat(r).hasSize(1);
            assertThat(r.get(0).descricao()).isEqualTo("Boa");
        }

        @Test
        void acentoEmArquivoWindows1252() throws IOException {
            String conteudo = """
                    OFXHEADER:100
                    CHARSET:1252

                    <OFX><BANKTRANLIST>
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261205<TRNAMT>-20.00<MEMO>Farmácia São João
                    </STMTTRN>
                    </BANKTRANLIST></OFX>
                    """;
            var r = parser.parse(arquivo(conteudo, Charset.forName("Windows-1252")));

            assertThat(r.get(0).descricao()).isEqualTo("Farmácia São João");
        }

        @Test
        void arquivoSemTransacaoDevolveListaVazia() throws IOException {
            assertThat(parser.parse(arquivo(ofx("")))).isEmpty();
            assertThat(parser.parse(arquivo("isto não é um ofx"))).isEmpty();
        }

        @Test
        void valorZeroSegueOTrnType() throws IOException {
            var r = parser.parse(arquivo(ofx("""
                    <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261205<TRNAMT>0.00<MEMO>Tarifa isenta
                    </STMTTRN>
                    """)));

            assertThat(r.get(0).tipo()).isEqualTo(TipoTransacao.DESPESA);
            assertThat(r.get(0).valor()).isEqualByComparingTo("0");
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("CSV do Inter")
    class Inter {

        private final CsvInterParser parser = new CsvInterParser();

        @Test
        void leSeparadorPontoEVirgulaComValorEmVirgulaDecimal() throws IOException {
            var r = parser.parse(arquivo("""
                    Extrato Conta Corrente
                    Periodo: 01/12/2026 a 31/12/2026

                    Data Lançamento;Histórico;Descrição;Valor;Saldo
                    05/12/2026;Pix enviado;Padaria do Ze;-12,90;1000,00
                    06/12/2026;Pix recebido;Salario;5000,00;6000,00
                    """));

            assertThat(r).hasSize(2);
            assertThat(r.get(0).valor()).isEqualByComparingTo("12.90");
            assertThat(r.get(0).tipo()).isEqualTo(TipoTransacao.DESPESA);
            assertThat(r.get(0).data()).isEqualTo(LocalDate.of(2026, 12, 5));
            assertThat(r.get(1).valor()).isEqualByComparingTo("5000.00");
            assertThat(r.get(1).tipo()).isEqualTo(TipoTransacao.RECEITA);
        }

        @Test
        void ignoraOBomDoInicioDoArquivo() throws IOException {
            var r = parser.parse(arquivo("﻿" + """
                    Data Lançamento;Descrição;Valor
                    05/12/2026;Mercado;-230,00
                    """));

            assertThat(r).hasSize(1);
            assertThat(r.get(0).descricao()).isEqualTo("Mercado");
        }

        @Test
        void linhaComValorIlegivelNaoDerrubaOResto() throws IOException {
            var r = parser.parse(arquivo("""
                    Data Lançamento;Descrição;Valor
                    05/12/2026;Quebrada;abc
                    06/12/2026;Boa;-10,00
                    """));

            assertThat(r).hasSize(1);
            assertThat(r.get(0).descricao()).isEqualTo("Boa");
        }

        @Test
        void arquivoSemCabecalhoReconhecivelDevolveVazio() throws IOException {
            assertThat(parser.parse(arquivo("uma;coisa;qualquer\n1;2;3\n"))).isEmpty();
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("CSV do Nubank")
    class Nubank {

        private final CsvNubankParser parser = new CsvNubankParser();

        @Test
        void negativoViraDespesaEPositivoViraReceita() throws IOException {
            var r = parser.parse(arquivo("""
                    Data,Valor,Identificador,Descrição
                    05/12/2026,-12.90,abc-123,Compra na padaria
                    06/12/2026,5000.00,def-456,Transferência recebida
                    """));

            assertThat(r).hasSize(2);
            assertThat(r.get(0).tipo()).isEqualTo(TipoTransacao.DESPESA);
            assertThat(r.get(0).valor()).isEqualByComparingTo("12.90");
            assertThat(r.get(0).descricao()).isEqualTo("Compra na padaria");
            assertThat(r.get(1).tipo()).isEqualTo(TipoTransacao.RECEITA);
        }

        @Test
        void linhaCurtaDemaisEhIgnorada() throws IOException {
            var r = parser.parse(arquivo("""
                    Data,Valor,Identificador,Descrição
                    05/12/2026,-12.90
                    06/12/2026,-20.00,xyz,Farmacia
                    """));

            assertThat(r).hasSize(1);
            assertThat(r.get(0).descricao()).isEqualTo("Farmacia");
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Todos os leitores, regras que valem para qualquer um")
    class ParaTodos {

        private List<Object> leitores() {
            return List.of(new OfxParser(), new CsvInterParser(), new CsvC6Parser(),
                    new CsvNubankParser(), new CsvCaixaParser(), new CsvBradescoParser(), new CsvBBParser());
        }

        @Test
        void arquivoVazioNaoQuebraNenhumLeitor() throws IOException {
            var vazio = arquivo("");
            assertThat(new OfxParser().parse(vazio)).isEmpty();
            assertThat(new CsvInterParser().parse(vazio)).isEmpty();
            assertThat(new CsvC6Parser().parse(vazio)).isEmpty();
            assertThat(new CsvNubankParser().parse(vazio)).isEmpty();
            assertThat(new CsvCaixaParser().parse(vazio)).isEmpty();
            assertThat(new CsvBradescoParser().parse(vazio)).isEmpty();
            assertThat(new CsvBBParser().parse(vazio)).isEmpty();
        }

        @Test
        void arquivoComLixoNaoQuebraNenhumLeitor() throws IOException {
            var lixo = arquivo("%PDF-1.4\n\u0000\u0001 binário qualquer\n;;;;\n");
            assertThat(new OfxParser().parse(lixo)).isEmpty();
            assertThat(new CsvInterParser().parse(lixo)).isEmpty();
            assertThat(new CsvC6Parser().parse(lixo)).isEmpty();
            assertThat(new CsvNubankParser().parse(lixo)).isEmpty();
            assertThat(new CsvCaixaParser().parse(lixo)).isEmpty();
            assertThat(new CsvBradescoParser().parse(lixo)).isEmpty();
            assertThat(new CsvBBParser().parse(lixo)).isEmpty();
        }

        @Test
        void todos0sLeitoresExistem() {
            assertThat(leitores()).hasSize(7);
        }
    }
}
