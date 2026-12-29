package com.teilon.financeiro.dto;

import java.util.List;

/**
 * O que será apagado junto com um registro, para a tela poder dizer exatamente
 * o que o usuário vai perder antes de ele confirmar.
 *
 * @param nome     o registro que será apagado
 * @param vinculos o que vai junto, só o que tem quantidade maior que zero
 */
public record ExclusaoPreviaResponse(String nome, List<Vinculo> vinculos) {

    /**
     * @param rotulo texto já no plural certo ("3 faturas", "1 saldo mensal")
     */
    public record Vinculo(String rotulo, long quantidade) {}

    /** Monta o rótulo no singular ou plural conforme a quantidade. */
    public static Vinculo vinculo(long quantidade, String singular, String plural) {
        return new Vinculo(quantidade + " " + (quantidade == 1 ? singular : plural), quantidade);
    }
}
