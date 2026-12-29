package com.teilon.financeiro.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class CotacaoService {

    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * Chave da brapi.dev. Sem ela a API responde 401 desde que passou a exigir
     * cadastro, e toda atualização falha em silêncio. Vem da variável de
     * ambiente BRAPI_TOKEN.
     */
    @Value("${brapi.token:}")
    private String brapiToken;

    /** true quando a chave não foi configurada — serve para avisar quem chamou. */
    public boolean semChave() {
        return brapiToken == null || brapiToken.isBlank();
    }

    /**
     * Busca o preço atual de um ativo da B3 via brapi.dev.
     * Retorna null se o ticker for inválido ou a API estiver indisponível.
     */
    @SuppressWarnings("unchecked")
    public BigDecimal buscarPreco(String ticker) {
        if (ticker == null || ticker.isBlank()) return null;
        String url = "https://brapi.dev/api/quote/" + ticker.toUpperCase().trim();
        try {
            HttpHeaders headers = new HttpHeaders();
            if (!semChave()) headers.setBearerAuth(brapiToken.trim());
            ResponseEntity<Map> response = restTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
            Map<?, ?> body = response.getBody();
            if (body == null) return null;

            List<Map<?, ?>> results = (List<Map<?, ?>>) body.get("results");
            if (results == null || results.isEmpty()) return null;

            Object price = results.get(0).get("regularMarketPrice");
            if (price == null) return null;

            return new BigDecimal(price.toString());
        } catch (Exception e) {
            log.warn("Erro ao buscar cotação para {}: {}", ticker, e.getMessage());
            return null;
        }
    }
}
