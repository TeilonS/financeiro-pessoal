package com.teilon.financeiro.dto;

import com.teilon.financeiro.service.parser.TransacaoImportada;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma transação que a importação pulou por já estar no banco.
 * Devolvida para o usuário poder conferir o que não entrou.
 */
public record TransacaoDuplicadaResponse(
        String descricao,
        BigDecimal valor,
        LocalDate data,
        String tipo
) {
    public static TransacaoDuplicadaResponse of(TransacaoImportada t) {
        return new TransacaoDuplicadaResponse(t.descricao(), t.valor(), t.data(), t.tipo().name());
    }
}
