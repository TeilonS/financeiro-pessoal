package com.teilon.financeiro.dto;

import com.teilon.financeiro.model.FrequenciaRecorrencia;
import com.teilon.financeiro.model.TipoTransacao;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param diaReferencia muda de significado conforme a frequência:
 *                      MENSAL  → dia do mês, 1 a 31;
 *                      SEMANAL → dia da semana, 1 (segunda) a 7 (domingo);
 *                      ANUAL   → mês do ano, 1 (janeiro) a 12 (dezembro).
 *                      A faixa única de 1 a 28 que valia antes aceitava semanal
 *                      no "dia 8" e anual no "mês 20", que não existem, e ainda
 *                      recusava mensal no dia 31, que é legítimo.
 */
public record RecorrenciaRequest(
        @NotBlank String descricao,
        @NotNull @Positive BigDecimal valor,
        @NotNull TipoTransacao tipo,
        @NotNull FrequenciaRecorrencia frequencia,
        @NotNull @Min(1) @Max(31) Integer diaReferencia,
        @NotNull LocalDate dataInicio,
        LocalDate dataFim,
        @NotNull Long categoriaId
) {

    @AssertTrue(message = "Para recorrência semanal, informe o dia da semana de 1 (segunda) a 7 (domingo)")
    public boolean isDiaDaSemanaValido() {
        return frequencia != FrequenciaRecorrencia.SEMANAL
                || (diaReferencia != null && diaReferencia >= 1 && diaReferencia <= 7);
    }

    @AssertTrue(message = "Para recorrência anual, informe o mês de 1 (janeiro) a 12 (dezembro)")
    public boolean isMesDoAnoValido() {
        return frequencia != FrequenciaRecorrencia.ANUAL
                || (diaReferencia != null && diaReferencia >= 1 && diaReferencia <= 12);
    }

    @AssertTrue(message = "A data de término não pode ser anterior à data de início")
    public boolean isPeriodoValido() {
        return dataFim == null || dataInicio == null || !dataFim.isBefore(dataInicio);
    }
}
