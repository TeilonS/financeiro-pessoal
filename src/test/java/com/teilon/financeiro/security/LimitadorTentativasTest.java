package com.teilon.financeiro.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Limitador de tentativas")
class LimitadorTentativasTest {

    private static final int MAXIMO = 5;

    private LimitadorTentativas limitador;

    @BeforeEach
    void setUp() {
        limitador = new LimitadorTentativas();
    }

    @Test
    void quemNuncaErrouPodeTentar() {
        assertThat(limitador.permitido("ip:10.0.0.1", MAXIMO)).isTrue();
        assertThat(limitador.esperaRestante("ip:10.0.0.1", MAXIMO)).isZero();
    }

    @Test
    void bloqueiaSomenteDepoisDeEstourarOLimite() {
        for (int i = 0; i < MAXIMO; i++) {
            assertThat(limitador.permitido("ip:10.0.0.1", MAXIMO))
                    .as("tentativa %d ainda deve passar", i + 1).isTrue();
            limitador.registrarFalha("ip:10.0.0.1");
        }
        assertThat(limitador.permitido("ip:10.0.0.1", MAXIMO)).isFalse();
    }

    @Test
    void acertarASenhaLimpaOHistorico() {
        for (int i = 0; i < MAXIMO; i++) limitador.registrarFalha("email:fulana@exemplo.invalido");
        assertThat(limitador.permitido("email:fulana@exemplo.invalido", MAXIMO)).isFalse();

        limitador.limpar("email:fulana@exemplo.invalido");

        assertThat(limitador.permitido("email:fulana@exemplo.invalido", MAXIMO)).isTrue();
    }

    @Test
    void bloquearUmNaoBloqueiaOsOutros() {
        for (int i = 0; i < MAXIMO; i++) limitador.registrarFalha("email:atacante@exemplo.invalido");

        assertThat(limitador.permitido("email:atacante@exemplo.invalido", MAXIMO)).isFalse();
        assertThat(limitador.permitido("email:fulana@exemplo.invalido", MAXIMO)).isTrue();
        assertThat(limitador.permitido("ip:10.0.0.9", MAXIMO)).isTrue();
    }

    @Test
    void esperaRestanteAparecePara_quemEstaBloqueado() {
        for (int i = 0; i < MAXIMO; i++) limitador.registrarFalha("ip:10.0.0.1");

        var espera = limitador.esperaRestante("ip:10.0.0.1", MAXIMO);

        assertThat(espera).isPositive();
        assertThat(espera.toMinutes()).isLessThanOrEqualTo(15);
    }

    @Test
    void naoGuardaChaveQueFoiLimpa() {
        limitador.registrarFalha("ip:10.0.0.1");
        assertThat(limitador.tamanho()).isEqualTo(1);

        limitador.limpar("ip:10.0.0.1");

        assertThat(limitador.tamanho()).isZero();
    }

    @Test
    void depoisDaJanelaPodeTentarDeNovo() {
        var relogio = new RelogioDeTeste(Instant.parse("2026-12-29T10:00:00Z"));
        var lim = new LimitadorTentativas(relogio);
        for (int i = 0; i < MAXIMO; i++) lim.registrarFalha("ip:10.0.0.1");
        assertThat(lim.permitido("ip:10.0.0.1", MAXIMO)).isFalse();

        relogio.avancar(Duration.ofMinutes(14));
        assertThat(lim.permitido("ip:10.0.0.1", MAXIMO)).as("14 min: ainda bloqueado").isFalse();

        relogio.avancar(Duration.ofMinutes(2));
        assertThat(lim.permitido("ip:10.0.0.1", MAXIMO)).as("16 min: liberado").isTrue();
    }

    @Test
    void aEsperaDiminuiComOTempo() {
        var relogio = new RelogioDeTeste(Instant.parse("2026-12-29T10:00:00Z"));
        var lim = new LimitadorTentativas(relogio);
        for (int i = 0; i < MAXIMO; i++) lim.registrarFalha("ip:10.0.0.1");

        assertThat(lim.esperaRestante("ip:10.0.0.1", MAXIMO).toMinutes()).isEqualTo(15);
        relogio.avancar(Duration.ofMinutes(10));
        assertThat(lim.esperaRestante("ip:10.0.0.1", MAXIMO).toMinutes()).isEqualTo(5);
        relogio.avancar(Duration.ofMinutes(6));
        assertThat(lim.esperaRestante("ip:10.0.0.1", MAXIMO)).isZero();
    }

    @Test
    void oMapaNaoCresceParaSempre() {
        var relogio = new RelogioDeTeste(Instant.parse("2026-12-29T10:00:00Z"));
        var lim = new LimitadorTentativas(relogio);

        // 600 IPs diferentes erram uma vez cada — o padrão de quem varre a
        // internet. Passa do limite da faxina, mas nada venceu ainda.
        for (int i = 0; i < 600; i++) lim.registrarFalha("ip:10.0." + (i / 250) + "." + (i % 250));
        assertThat(lim.tamanho()).isEqualTo(600);

        // Passada a janela, a próxima falha dispara a faxina e o mapa encolhe
        // para só o que ainda vale.
        relogio.avancar(Duration.ofMinutes(16));
        for (int i = 0; i < 501; i++) lim.registrarFalha("ip:192.168.1." + (i % 250));

        assertThat(lim.tamanho()).as("os 600 antigos venceram e saíram").isLessThanOrEqualTo(250);
    }

    /** Relógio que só anda quando mandam. */
    private static final class RelogioDeTeste extends Clock {
        private Instant agora;
        RelogioDeTeste(Instant inicio) { this.agora = inicio; }
        void avancar(Duration d) { agora = agora.plus(d); }
        @Override public Instant instant() { return agora; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    @Test
    void limiteMenorBloqueiaAntes() {
        limitador.registrarFalha("ip:10.0.0.1");
        limitador.registrarFalha("ip:10.0.0.1");

        assertThat(limitador.permitido("ip:10.0.0.1", 2)).isFalse();
        assertThat(limitador.permitido("ip:10.0.0.1", 5)).isTrue();
    }

    @Test
    void chamadasDeThreadsDiferentesNaoPerdemContagem() throws InterruptedException {
        int threads = 8, porThread = 25;
        var tarefas = new Thread[threads];
        for (int t = 0; t < threads; t++) {
            tarefas[t] = new Thread(() -> {
                for (int i = 0; i < porThread; i++) limitador.registrarFalha("ip:10.0.0.1");
            });
            tarefas[t].start();
        }
        for (Thread t : tarefas) t.join();

        // Com 200 falhas registradas, qualquer limite razoável está estourado.
        assertThat(limitador.permitido("ip:10.0.0.1", 100)).isFalse();
    }
}
