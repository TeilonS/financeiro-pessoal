package com.teilon.financeiro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * O que aconteceria se este arquivo de backup fosse importado, sem gravar nada.
 *
 * <p>Existe para a pessoa conferir antes: a importação soma ao que já está na
 * conta, e um arquivo importado duas vezes dobrava os lançamentos sem aviso.
 * Repetido aqui significa mesma descrição, valor, data, tipo e categoria — pode
 * ser de fato a mesma coisa, ou duas compras iguais no mesmo dia. Quem sabe é a
 * pessoa, e por isso a lista vem inteira em vez de só a contagem.
 *
 * @param repetidos lançamentos do arquivo que já existem na conta
 */
public record PreviaImportacaoResponse(
        String versaoDoArquivo,
        int categoriasNoArquivo,
        int categoriasNovas,
        int lancamentosNoArquivo,
        int lancamentosNovos,
        int orcamentosNoArquivo,
        int orcamentosNovos,
        int cartoesNoArquivo,
        int recorrenciasNoArquivo,
        List<LancamentoRepetido> repetidos
) {
    public record LancamentoRepetido(
            String descricao,
            BigDecimal valor,
            LocalDate data,
            String tipo,
            String categoria,
            int vezesNoArquivo,
            int vezesNaConta
    ) {}
}
