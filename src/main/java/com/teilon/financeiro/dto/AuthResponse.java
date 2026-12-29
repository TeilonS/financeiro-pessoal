package com.teilon.financeiro.dto;

/**
 * Resposta do login e do cadastro.
 *
 * <p>Não traz o token: ele vai no cookie httpOnly {@code auth_token}, que o
 * navegador manda sozinho nas chamadas seguintes. Devolver o token também no
 * corpo o deixava ao alcance de qualquer JavaScript da página e de qualquer
 * log que registre resposta, sem que nada no app precisasse dele.
 */
public record AuthResponse(
        String email,
        String nome
) {}
