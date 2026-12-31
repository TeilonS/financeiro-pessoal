package com.teilon.financeiro.service;

import com.teilon.financeiro.dto.AuthResponse;
import com.teilon.financeiro.dto.LoginRequest;
import com.teilon.financeiro.dto.RegisterRequest;
import com.teilon.financeiro.model.PasswordResetToken;
import com.teilon.financeiro.model.Usuario;
import com.teilon.financeiro.repository.PasswordResetTokenRepository;
import com.teilon.financeiro.repository.UsuarioRepository;
import com.teilon.financeiro.security.JwtUtil;
import com.teilon.financeiro.security.ProtecaoForcaBruta;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final ProtecaoForcaBruta protecao;

    /** Vazio deixa o cadastro aberto, que é o comportamento de hoje. */
    @Value("${app.convite-cadastro:}")
    private String conviteEsperado;
    private final PasswordResetTokenRepository tokenRepository;
    private final EmailService emailService;

    @Value("${frontend.url:http://localhost:5173}")
    private String frontendUrl;

    public ResultadoAutenticacao registrar(RegisterRequest request, HttpServletRequest http) {
        protecao.verificar(http, request.email());
        exigirConvite(request.convite(), http, request.email());
        if (usuarioRepository.existsByEmail(request.email())) {
            throw new IllegalStateException("Email já cadastrado");
        }

        var usuario = Usuario.builder()
                .nome(request.nome())
                .email(request.email())
                .senha(passwordEncoder.encode(request.senha()))
                .build();

        usuarioRepository.save(usuario);

        var token = jwtUtil.gerarToken(usuario.getEmail());
        return new ResultadoAutenticacao(token, new AuthResponse(usuario.getEmail(), usuario.getNome()));
    }

    /**
     * O que o controller precisa para responder: o corpo público e o token, que
     * vai só para o cookie httpOnly. Não é DTO de API — o token não sai daqui
     * para o JSON.
     */
    public record ResultadoAutenticacao(String token, AuthResponse corpo) {}

    /**
     * Recusa cadastro sem o código de convite, quando houver um configurado.
     *
     * <p>Com a variável vazia — que é como está hoje — o cadastro continua
     * aberto a qualquer um que chegue na página. Definir CONVITE_CADASTRO no
     * servidor fecha a porta sem precisar publicar nada.
     */
    private void exigirConvite(String informado, HttpServletRequest http, String email) {
        if (conviteEsperado == null || conviteEsperado.isBlank()) return;
        if (informado != null && conviteEsperado.trim().equals(informado.trim())) return;
        // Conta como tentativa fracassada: sem isto, dava para adivinhar o
        // código de convite sem limite nenhum.
        protecao.registrarFalha(http, email);
        throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,
                "Código de convite inválido. Peça um a quem administra o app.");
    }

    public ResultadoAutenticacao login(LoginRequest request, HttpServletRequest http) {
        protecao.verificar(http, request.email());
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.senha())
            );
        } catch (AuthenticationException e) {
            protecao.registrarFalha(http, request.email());
            throw e;
        }
        protecao.registrarSucesso(http, request.email());

        var usuario = usuarioRepository.findByEmail(request.email())
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Usuário não encontrado"));
        var token = jwtUtil.gerarToken(usuario.getEmail());
        return new ResultadoAutenticacao(token, new AuthResponse(usuario.getEmail(), usuario.getNome()));
    }

    @Transactional
    public void solicitarRecuperacaoSenha(String email, HttpServletRequest http) {
        protecao.verificar(http, email);
        protecao.registrarFalha(http, email);  // conta sempre: pedir link não exige acertar nada
        var usuarioOpt = usuarioRepository.findByEmail(email);
        // Não revelar se email existe ou não (anti-enumeração)
        if (usuarioOpt.isEmpty()) return;

        Usuario usuario = usuarioOpt.get();

        // Invalida tokens anteriores do mesmo email
        tokenRepository.deleteByEmail(email);

        String token = UUID.randomUUID().toString();
        tokenRepository.save(PasswordResetToken.builder()
                .token(token)
                .email(email)
                .expiresAt(LocalDateTime.now().plusHours(1))
                .build());

        String link = frontendUrl + "/reset-password?token=" + token;
        emailService.enviarEmailRecuperacaoSenha(email, usuario.getNome(), link);
    }

    public void alterarSenha(String emailAutenticado, String senhaAtual, String novaSenha) {
        var usuario = usuarioRepository.findByEmail(emailAutenticado)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Usuário não encontrado"));

        if (!passwordEncoder.matches(senhaAtual, usuario.getSenha())) {
            throw new IllegalArgumentException("Senha atual incorreta.");
        }

        usuario.setSenha(passwordEncoder.encode(novaSenha));
        usuarioRepository.save(usuario);
    }

    @Transactional
    public void resetarSenha(String token, String novaSenha) {
        var resetToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Link inválido ou expirado."));

        if (resetToken.isUsed()) {
            throw new IllegalArgumentException("Este link já foi utilizado.");
        }
        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Link expirado. Solicite um novo.");
        }

        var usuario = usuarioRepository.findByEmail(resetToken.getEmail())
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Usuário não encontrado"));

        usuario.setSenha(passwordEncoder.encode(novaSenha));
        usuarioRepository.save(usuario);

        resetToken.setUsed(true);
        tokenRepository.save(resetToken);
    }
}
