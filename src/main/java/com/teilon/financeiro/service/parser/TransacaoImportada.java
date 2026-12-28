package com.teilon.financeiro.service.parser;

import com.teilon.financeiro.model.TipoTransacao;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma transação lida de um extrato, antes de virar lançamento.
 *
 * @param fitid identificador que o banco dá à transação no OFX (tag FITID).
 *              Nulo nos formatos CSV, que não trazem identificador próprio.
 */
public record TransacaoImportada(
        String descricao,
        BigDecimal valor,
        LocalDate data,
        TipoTransacao tipo,
        String fitid
) {
    /** Transação vinda de extrato sem identificador próprio (os CSV). */
    public TransacaoImportada(String descricao, BigDecimal valor, LocalDate data, TipoTransacao tipo) {
        this(descricao, valor, data, tipo, null);
    }
}
