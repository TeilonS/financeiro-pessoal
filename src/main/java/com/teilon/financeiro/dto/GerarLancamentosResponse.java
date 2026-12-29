package com.teilon.financeiro.dto;

import java.util.List;

/**
 * @param ignoradas descrições das recorrências que não puderam ser processadas,
 *                  por terem diaReferencia incompatível com a frequência. Antes
 *                  uma dessas derrubava a geração inteira com erro 500.
 */
public record GerarLancamentosResponse(
        int gerados,
        List<LancamentoResponse> lancamentos,
        List<String> ignoradas
) {}
