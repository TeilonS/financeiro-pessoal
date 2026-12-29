package com.teilon.financeiro.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String senha;

    @Column(precision = 15, scale = 2)
    private java.math.BigDecimal reservaEmergencia;

    /**
     * Quando a senha foi trocada pela última vez, truncado para segundos.
     *
     * <p>Token emitido antes disso é recusado, para que trocar a senha derrube as
     * sessões abertas em outros aparelhos. Truncado porque o JWT guarda a emissão
     * em segundos inteiros: com milissegundos, o cookie novo emitido logo após a
     * troca pareceria anterior a ela e seria recusado na hora.
     *
     * <p>Aceita nulo: quem nunca trocou a senha não tem a data, e aí nenhum token
     * é recusado por este motivo.
     */
    @Column
    private java.time.LocalDateTime senhaAlteradaEm;
}
