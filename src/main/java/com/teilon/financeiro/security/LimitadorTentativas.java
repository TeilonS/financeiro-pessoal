package com.teilon.financeiro.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conta tentativas fracassadas por chave numa janela de tempo.
 *
 * <p>Serve para que uma senha não possa ser adivinhada por repetição. Sem isso,
 * o login aceitava quantas tentativas viessem, na velocidade que viessem.
 *
 * <p>A contagem fica em memória, de propósito: o app é de uma família, o volume
 * é baixo, e guardar no banco uma linha por tentativa fracassada criaria mais
 * problema do que resolve. O preço é que uma reinicialização do serviço zera a
 * contagem — aceitável, porque quem está adivinhando senha não controla quando
 * o serviço reinicia.
 *
 * <p>Só tentativa <b>fracassada</b> conta. Acertar a senha limpa o histórico
 * daquela chave, para que o uso normal nunca esbarre no limite.
 */
@Slf4j
@Component
public class LimitadorTentativas {

    /** Quanto tempo a chave fica bloqueada depois de estourar o limite. */
    private static final Duration JANELA = Duration.ofMinutes(15);

    /** A partir deste tamanho, vale varrer o mapa atrás de filas já vencidas. */
    private static final int TAMANHO_PARA_FAXINA = 500;

    private final Map<String, Deque<Instant>> falhas = new ConcurrentHashMap<>();

    /**
     * De onde vem "agora". Em produção é o relógio do sistema; no teste, um
     * relógio que dá para adiantar — sem isso não haveria como verificar que a
     * contagem realmente vence depois de 15 minutos, a não ser esperando 15
     * minutos.
     */
    private final Clock relogio;

    public LimitadorTentativas() {
        this(Clock.systemDefaultZone());
    }

    LimitadorTentativas(Clock relogio) {
        this.relogio = relogio;
    }

    /**
     * @return true se a chave ainda pode tentar; false se estourou o limite
     */
    public boolean permitido(String chave, int maximo) {
        return contarRecentes(chave) < maximo;
    }

    public void registrarFalha(String chave) {
        // computeIfAbsent garante uma fila só por chave, mas a fila em si não é
        // segura para várias threads: o acesso a ela é sempre sincronizado nela
        // mesma, aqui e nos outros métodos.
        Deque<Instant> lista = falhas.computeIfAbsent(chave, k -> new ArrayDeque<>());
        synchronized (lista) {
            descartarVelhas(lista);
            lista.addLast(relogio.instant());
        }
        if (falhas.size() > TAMANHO_PARA_FAXINA) faxina();
    }

    /**
     * Remove do mapa as chaves cuja janela já passou por inteiro.
     *
     * <p>Sem isso o mapa só cresce: cada IP que errou uma senha uma vez e nunca
     * mais voltou deixaria uma entrada para sempre. A remoção não acontece na
     * contagem porque ali outra thread pode estar com a mesma fila na mão.
     */
    private void faxina() {
        falhas.entrySet().removeIf(e -> {
            Deque<Instant> lista = e.getValue();
            synchronized (lista) {
                descartarVelhas(lista);
                return lista.isEmpty();
            }
        });
        log.debug("Faxina no limitador de tentativas: {} chaves restantes", falhas.size());
    }

    /** Chamado quando a pessoa acerta: o histórico de erros dela deixa de pesar. */
    public void limpar(String chave) {
        falhas.remove(chave);
    }

    /** Quanto falta para a chave poder tentar de novo. Zero se já pode. */
    public Duration esperaRestante(String chave, int maximo) {
        Deque<Instant> lista = falhas.get(chave);
        if (lista == null) return Duration.ZERO;
        synchronized (lista) {
            descartarVelhas(lista);
            if (lista.size() < maximo) return Duration.ZERO;
            Instant maisAntiga = lista.peekFirst();
            if (maisAntiga == null) return Duration.ZERO;
            Duration restante = JANELA.minus(Duration.between(maisAntiga, relogio.instant()));
            return restante.isNegative() ? Duration.ZERO : restante;
        }
    }

    private int contarRecentes(String chave) {
        Deque<Instant> lista = falhas.get(chave);
        if (lista == null) return 0;
        synchronized (lista) {
            descartarVelhas(lista);
            return lista.size();
        }
    }

    /**
     * Tira da fila o que já saiu da janela.
     *
     * <p>Quem chama precisa estar sincronizado na própria fila. A chave não é
     * removida do mapa aqui: fazer isso enquanto outra thread acabou de pegar a
     * mesma fila faria a falha dela cair numa fila órfã, que ninguém mais lê.
     * A limpeza do mapa fica para {@link #limpar(String)}, no acerto de senha.
     */
    private void descartarVelhas(Deque<Instant> lista) {
        Instant limite = relogio.instant().minus(JANELA);
        while (!lista.isEmpty() && lista.peekFirst().isBefore(limite)) {
            lista.pollFirst();
        }
    }

    /** Só para teste: quantas chaves estão sendo lembradas agora. */
    int tamanho() {
        return falhas.size();
    }
}
