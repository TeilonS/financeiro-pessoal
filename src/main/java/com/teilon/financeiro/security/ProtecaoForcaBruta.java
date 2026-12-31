package com.teilon.financeiro.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

/**
 * Barra repetição em login, cadastro e recuperação de senha.
 *
 * <p>Conta de dois jeitos ao mesmo tempo, e qualquer um dos dois basta para
 * bloquear:
 *
 * <ul>
 *   <li><b>por e-mail</b> — impede adivinhar a senha de uma conta específica,
 *       mesmo que o atacante troque de IP a cada tentativa;
 *   <li><b>por IP</b> — impede varrer muitas contas a partir do mesmo lugar.
 * </ul>
 *
 * <p>O limite por IP é mais folgado, de propósito: a família inteira pode estar
 * atrás do mesmo IP de casa, e errar a senha algumas vezes é normal.
 *
 * <p><b>De onde vem o IP:</b> o backend roda no Render, que recebe a requisição
 * na borda e repassa o endereço real em {@code X-Forwarded-For}. Para o Spring
 * enxergar esse endereço em vez do IP interno do Render, é preciso
 * {@code server.forward-headers-strategy=framework}, configurado em
 * application.properties. Sem isso, todo mundo chega com o mesmo endereço e o
 * limite por IP bloquearia a família junto.
 *
 * <p><b>Ao migrar para servidor próprio com nginx</b>, isto precisa ser
 * revisto: confiar no cabeçalho só vale quando quem o preenche é um proxy sob
 * seu controle. Exposto direto na internet, qualquer um forja o cabeçalho e o
 * limite deixa de existir.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProtecaoForcaBruta {

    private static final int MAX_POR_EMAIL = 5;
    private static final int MAX_POR_IP = 20;

    private final LimitadorTentativas limitador;

    /** Chamar antes de tentar autenticar. Lança 429 se já estourou. */
    public void verificar(HttpServletRequest request, String email) {
        verificarChave(chaveEmail(email), MAX_POR_EMAIL,
                "Muitas tentativas para esta conta.");
        verificarChave(chaveIp(request), MAX_POR_IP,
                "Muitas tentativas a partir deste endereço.");
    }

    /** Chamar quando a tentativa falhar. */
    public void registrarFalha(HttpServletRequest request, String email) {
        limitador.registrarFalha(chaveEmail(email));
        limitador.registrarFalha(chaveIp(request));
        log.info("Tentativa de autenticação sem sucesso para {}", mascarar(email));
    }

    /** Chamar quando a tentativa der certo: zera o histórico de quem acertou. */
    public void registrarSucesso(HttpServletRequest request, String email) {
        limitador.limpar(chaveEmail(email));
        limitador.limpar(chaveIp(request));
    }

    private void verificarChave(String chave, int maximo, String mensagem) {
        if (limitador.permitido(chave, maximo)) return;
        Duration espera = limitador.esperaRestante(chave, maximo);
        long minutos = Math.max(1, espera.toMinutes());
        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                mensagem + " Tente de novo em " + minutos + (minutos == 1 ? " minuto." : " minutos."));
    }

    private String chaveEmail(String email) {
        return "email:" + (email == null ? "" : email.trim().toLowerCase());
    }

    private String chaveIp(HttpServletRequest request) {
        return "ip:" + (request == null ? "" : request.getRemoteAddr());
    }

    /** E-mail não vai inteiro para o log. */
    private String mascarar(String email) {
        if (email == null || !email.contains("@")) return "conta não informada";
        String[] partes = email.split("@", 2);
        String inicio = partes[0].isEmpty() ? "" : partes[0].substring(0, 1);
        return inicio + "***@" + partes[1];
    }
}
