package br.edu.ifsp.funxyApp.security;

import org.springframework.web.filter.OncePerRequestFilter;

import com.auth0.jwt.exceptions.JWTVerificationException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.List;

public class JwtFiltroAutenticacao extends OncePerRequestFilter {

    private final TokenService tokenService;

    public JwtFiltroAutenticacao(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorization = request.getHeader("Authorization"); // checa se o header da requisção tem esse campo

        if (authorization == null || !authorization.startsWith("Bearer ")) {
            // A configuração de segurança decide se a rota aceita acesso anônimo.
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring("Bearer ".length()); // pega só o jwt

        try {
            Long usuarioId = tokenService.obterIdUsuarioAcess(token);

            var autenticacao = new UsernamePasswordAuthenticationToken(
                    usuarioId, null, List.of()
            );

            var contexto = SecurityContextHolder.createEmptyContext();
            contexto.setAuthentication(autenticacao);
            SecurityContextHolder.setContext(contexto); // token é validado, então seta a autenticação para o próximo filtro (depende da configuração so spring security)

        } catch (JWTVerificationException | NumberFormatException e) {
            // se o token for inválido ou o id não for numérico, limpa o contexto e encerra com 401  (UNAUTHORIZED)
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        // passa a requisição autenticada pro próximo filtro
        filterChain.doFilter(request, response);
    }
}