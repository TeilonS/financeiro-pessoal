package com.teilon.financeiro.service;

import com.teilon.financeiro.model.StatusTransacao;
import com.teilon.financeiro.model.TransacaoPendente;
import com.teilon.financeiro.service.parser.TransacaoImportada;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Separa, de um extrato recém-lido, o que já está no banco do que é novo.
 *
 * <p>Princípio: <b>na dúvida, deixa entrar.</b> Uma transação que entra de novo
 * aparece na tela e o usuário ignora com um clique. Uma transação descartada por
 * engano some sem aviso e só volta por SQL. Por isso só conta como já importado
 * o que tem evidência viva — ver {@link #contaComoJaImportada}.
 *
 * <p>Duas comparações, nesta ordem:
 *
 * <ol>
 *   <li><b>Pelo FITID</b> — o identificador que o banco dá à transação no OFX.
 *       Comparado junto com data e valor, porque bancos diferentes podem repetir
 *       o mesmo FITID.
 *   <li><b>Por data, valor, tipo e descrição, contando ocorrências</b> — para os
 *       CSV, que não têm identificador, e para o que foi importado antes de a
 *       coluna existir. Contar importa: duas compras iguais no mesmo dia são duas
 *       compras. Se o arquivo traz 2 e o banco já tem 1, entra 1.
 * </ol>
 *
 * <p>Transação do arquivo que tem FITID só é casada com registro antigo <i>sem</i>
 * FITID. Se os dois lados têm FITID e eles diferem, são transações distintas — é
 * o próprio banco afirmando isso.
 *
 * <p><b>Limitação conhecida:</b> a comparação por chave natural não distingue
 * conta nem banco, porque {@code TransacaoPendente} não guarda essa informação.
 * Duas contas do mesmo dono com uma despesa de mesmo valor, mesma data e mesma
 * descrição ("Pix enviado", "Tarifa mensal") no mesmo arquivo-período contam como
 * uma só. Quem chama deve devolver ao usuário a lista do que foi pulado, para que
 * isso seja visível.
 *
 * <p>Classe sem estado e sem acesso a banco. <b>Quem chama é responsável por
 * passar em {@code existentes} apenas registros do usuário autenticado.</b>
 */
@Component
public class DetectorDuplicatas {

    /**
     * @param novas      o que deve ser gravado
     * @param duplicadas o que foi pulado por já existir, para mostrar ao usuário
     */
    public record Resultado(List<TransacaoImportada> novas, List<TransacaoImportada> duplicadas) {}

    public Resultado separar(List<TransacaoImportada> importadas, List<TransacaoPendente> existentes) {
        if (importadas == null || importadas.isEmpty()) {
            return new Resultado(List.of(), List.of());
        }

        Map<String, TransacaoPendente> porFitid = new HashMap<>();
        // Por chave natural, a fila do que já está no banco. Os sem FITID ficam na
        // frente, para serem os primeiros a casar com uma transação que tem FITID.
        Map<String, Deque<TransacaoPendente>> estoque = new HashMap<>();

        for (TransacaoPendente p : existentes == null ? List.<TransacaoPendente>of() : existentes) {
            if (!contaComoJaImportada(p)) continue;

            boolean temFitid = temFitid(p.getFitid());
            if (temFitid) {
                porFitid.putIfAbsent(chaveFitid(p.getFitid(), p.getData(), p.getValor()), p);
            }
            Deque<TransacaoPendente> fila = estoque.computeIfAbsent(
                    chaveNatural(p.getData(), p.getValor(), p.getTipo().name(), p.getDescricao()),
                    k -> new ArrayDeque<>());
            if (temFitid) fila.addLast(p); else fila.addFirst(p);
        }

        List<TransacaoImportada> novas = new ArrayList<>();
        List<TransacaoImportada> duplicadas = new ArrayList<>();

        for (TransacaoImportada t : importadas) {
            boolean temFitid = temFitid(t.fitid());
            Deque<TransacaoPendente> fila =
                    estoque.get(chaveNatural(t.data(), t.valor(), t.tipo().name(), t.descricao()));

            if (temFitid) {
                TransacaoPendente casada = porFitid.remove(chaveFitid(t.fitid(), t.data(), t.valor()));
                if (casada != null) {
                    // Tira da fila também: a mesma linha do banco não pode absorver
                    // uma segunda transação do arquivo pela chave natural.
                    if (fila != null) fila.remove(casada);
                    duplicadas.add(t);
                    continue;
                }
            }

            // Com FITID, só casa com registro antigo sem FITID (gravado antes de a
            // coluna existir). Sem FITID, casa com qualquer um.
            boolean podeCasarPelaChaveNatural = fila != null && !fila.isEmpty()
                    && (!temFitid || !temFitid(fila.peekFirst().getFitid()));

            if (podeCasarPelaChaveNatural) {
                TransacaoPendente casada = fila.pollFirst();
                if (temFitid(casada.getFitid())) {
                    porFitid.remove(chaveFitid(casada.getFitid(), casada.getData(), casada.getValor()));
                }
                duplicadas.add(t);
                continue;
            }

            novas.add(t);
        }

        return new Resultado(novas, duplicadas);
    }

    /**
     * Só bloqueia a reimportação o registro que ainda representa algo vivo:
     * uma transação esperando revisão, ou uma que virou lançamento e o lançamento
     * ainda existe.
     *
     * <p>Fica de fora, de propósito:
     * <ul>
     *   <li><b>IGNORADA</b> — não existe "desfazer ignorar" na tela. Reimportar o
     *       extrato é o único jeito de recuperar uma linha ignorada por engano.
     *   <li><b>CONFIRMADA sem lançamento</b> — o lançamento foi apagado na tela de
     *       Lançamentos, que desfaz o vínculo e deixa este registro órfão. Apagar
     *       foi uma decisão do usuário; reimportar tem de conseguir trazer de volta.
     * </ul>
     */
    private boolean contaComoJaImportada(TransacaoPendente p) {
        if (p.getStatus() == StatusTransacao.PENDENTE) return true;
        return p.getStatus() == StatusTransacao.CONFIRMADA && p.getLancamento() != null;
    }

    private boolean temFitid(String fitid) {
        return fitid != null && !fitid.isBlank();
    }

    private String chaveFitid(String fitid, LocalDate data, BigDecimal valor) {
        return fitid.trim() + "|" + data + "|" + normalizarValor(valor);
    }

    private String chaveNatural(LocalDate data, BigDecimal valor, String tipo, String descricao) {
        return data + "|" + normalizarValor(valor) + "|" + tipo + "|" + normalizarDescricao(descricao);
    }

    /** 1200.50 e 1200.5 são o mesmo dinheiro. */
    private String normalizarValor(BigDecimal valor) {
        return valor == null ? "" : valor.stripTrailingZeros().toPlainString();
    }

    private String normalizarDescricao(String descricao) {
        return descricao == null ? "" : descricao.trim().toLowerCase().replaceAll("\\s+", " ");
    }
}
