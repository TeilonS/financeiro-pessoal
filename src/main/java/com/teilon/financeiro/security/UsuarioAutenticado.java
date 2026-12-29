package com.teilon.financeiro.security;

import com.teilon.financeiro.model.Usuario;
import lombok.Getter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * UserDetails que carrega também a data da última troca de senha.
 *
 * <p>Existe para o {@link JwtAuthFilter} poder recusar token emitido antes dessa
 * data sem fazer uma segunda consulta ao banco: o UserDetailsService já carregou
 * o usuário inteiro de qualquer forma.
 */
@Getter
public class UsuarioAutenticado extends User {

    private final transient LocalDateTime senhaAlteradaEm;

    public UsuarioAutenticado(Usuario usuario) {
        super(usuario.getEmail(), usuario.getSenha(),
              List.of(new SimpleGrantedAuthority("ROLE_USER")));
        this.senhaAlteradaEm = usuario.getSenhaAlteradaEm();
    }
}
