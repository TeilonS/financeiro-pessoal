package com.teilon.financeiro.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserDetailsServiceImpl userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String token = extrairToken(request);

        if (token == null || !jwtUtil.tokenValido(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        var email = jwtUtil.extrairEmail(token);

        try {
            var userDetails = userDetailsService.loadUserByUsername(email);

            // Token emitido antes da última troca de senha não vale mais: é assim
            // que trocar a senha derruba as sessões abertas em outros aparelhos.
            //
            // A comparação é "estritamente anterior", de propósito. O JWT guarda a
            // emissão em segundos inteiros, e o cookie novo de quem trocou a senha
            // nasce no mesmo segundo da troca: com "anterior ou igual", quem trocou
            // seria deslogado do próprio aparelho. O preço é uma janela de no
            // máximo um segundo — uma sessão criada no mesmo segundo da troca
            // sobrevive.
            if (userDetails instanceof UsuarioAutenticado u && u.getSenhaAlteradaEm() != null) {
                var emissao = jwtUtil.extrairEmissao(token);
                if (emissao == null || emissao.isBefore(u.getSenhaAlteradaEm())) {
                    log.debug("Token de {} recusado: emitido em {}, senha trocada em {}",
                            email, emissao, u.getSenhaAlteradaEm());
                    filterChain.doFilter(request, response);
                    return;
                }
            }

            var auth = new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities());
            auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(auth);
        } catch (org.springframework.security.core.userdetails.UsernameNotFoundException e) {
            // Usuário do token não existe mais — continua sem autenticação
        }

        filterChain.doFilter(request, response);
    }

    private String extrairToken(HttpServletRequest request) {
        // 1. Tenta Authorization header (compatibilidade e Swagger)
        var authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        // 2. Tenta cookie httpOnly (autenticação padrão do browser)
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("auth_token".equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
