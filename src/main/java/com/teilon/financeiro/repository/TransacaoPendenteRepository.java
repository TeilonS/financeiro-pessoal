package com.teilon.financeiro.repository;

import com.teilon.financeiro.model.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TransacaoPendenteRepository extends JpaRepository<TransacaoPendente, Long> {
    List<TransacaoPendente> findAllByUsuarioAndStatus(Usuario usuario, StatusTransacao status);
    List<TransacaoPendente> findAllByExtrato(ExtratoBruto extrato);
    Optional<TransacaoPendente> findByIdAndUsuario(Long id, Usuario usuario);
    List<TransacaoPendente> findAllByLancamento(Lancamento lancamento);

    /**
     * Tudo que o usuário já importou dentro de um intervalo de datas, em qualquer
     * status. Usado para detectar reimportação: uma transação já confirmada ou
     * ignorada também não deve entrar de novo.
     */
    List<TransacaoPendente> findAllByUsuarioAndDataBetween(Usuario usuario, LocalDate inicio, LocalDate fim);
}
