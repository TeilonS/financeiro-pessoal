package com.teilon.financeiro.dto;

import java.util.List;

/**
 * Resultado de uma tentativa de atualizar cotações.
 *
 * @param total       ativos com ticker cadastrado
 * @param atualizados quantos tiveram preço novo gravado
 * @param falharam    os tickers que não voltaram preço, para a tela poder dizer quais
 */
public record AtualizacaoCotacoesResponse(int total, int atualizados, List<String> falharam) {}
