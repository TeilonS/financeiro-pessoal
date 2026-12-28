package com.teilon.financeiro.service;

import com.teilon.financeiro.model.TransacaoPendente;
import com.teilon.financeiro.service.parser.TransacaoImportada;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Separa, de um extrato recém-lido, o que já está no banco do que é novo.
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
 * <p>Classe sem estado e sem acesso a banco: quem chama traz os registros já
 * carregados.
 */
@Component
public class DetectorDuplicatas {

    /**
     * @param novas      o que deve ser gravado
     * @param duplicadas quantas foram puladas por já existirem
     */
    public record Resultado(List<TransacaoImportada> novas, int duplicadas) {}

    public Resultado separar(List<TransacaoImportada> importadas, List<TransacaoPendente> existentes) {
        if (importadas == null || importadas.isEmpty()) {
            return new Resultado(List.of(), 0);
        }

        Set<String> fitidsExistentes = new HashSet<>();
        // Por chave natural, a fila do que já está no banco. Os sem FITID ficam na
        // frente, para serem os primeiros a casar com uma transação que tem FITID.
        Map<String, Deque<Boolean>> estoque = new HashMap<>();

        for (TransacaoPendente p : existentes == null ? List.<TransacaoPendente>of() : existentes) {
            boolean temFitid = p.getFitid() != null && !p.getFitid().isBlank();
            if (temFitid) {
                fitidsExistentes.add(chaveFitid(p.getFitid(), p.getData(), p.getValor()));
            }
            Deque<Boolean> fila = estoque.computeIfAbsent(
                    chaveNatural(p.getData(), p.getValor(), p.getTipo().name(), p.getDescricao()),
                    k -> new ArrayDeque<>());
            if (temFitid) fila.addLast(true); else fila.addFirst(false);
        }

        List<TransacaoImportada> novas = new ArrayList<>();
        int duplicadas = 0;

        for (TransacaoImportada t : importadas) {
            boolean temFitid = t.fitid() != null && !t.fitid().isBlank();
            String chaveNat = chaveNatural(t.data(), t.valor(), t.tipo().name(), t.descricao());
            Deque<Boolean> fila = estoque.get(chaveNat);

            if (temFitid && fitidsExistentes.contains(chaveFitid(t.fitid(), t.data(), t.valor()))) {
                duplicadas++;
                continue;
            }

            boolean casouPelaChaveNatural;
            if (temFitid) {
                // Só casa com registro antigo sem FITID (importado antes de a coluna existir).
                casouPelaChaveNatural = fila != null && !fila.isEmpty() && Boolean.FALSE.equals(fila.peekFirst());
            } else {
                casouPelaChaveNatural = fila != null && !fila.isEmpty();
            }

            if (casouPelaChaveNatural) {
                fila.pollFirst();
                duplicadas++;
                continue;
            }

            novas.add(t);
        }

        return new Resultado(novas, duplicadas);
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
