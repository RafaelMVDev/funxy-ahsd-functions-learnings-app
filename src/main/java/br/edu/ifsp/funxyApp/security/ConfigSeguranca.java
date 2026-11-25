package br.edu.ifsp.funxyApp.security;


import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;


@Configuration
public class ConfigSeguranca {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            TokenService tokenService
    ) throws Exception {

        return http
                // desativa o csrf, nesse caso oo cliente envia o jwt no header authorization em vez de usar cookie pra autenticar
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        // o spring verifica a autenticação a cada requisição sem guardar o login na sessão ( sessão Stateless
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> auth
                        // rotas públicas : não preciso de token para acesso
                        .requestMatchers(HttpMethod.POST,
                                "/auth/registro",
                                "/auth/login",
                                "/auth/atualizarTokens"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(errors -> errors
                        // devolve 401 se a rota exigir autenticação e a requisição não estiver autenticada
                        .authenticationEntryPoint((request, response, exception) ->
                                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED)
                        )
                )
                // roda o filtro jwt antes do filtro de usuário e senha
                .addFilterBefore(
                        new JwtFiltroAutenticacao(tokenService),
                        UsernamePasswordAuthenticationFilter.class
                )
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // gera o hash no cadastro e confere a senha com o hash no login
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration configuration
    ) throws Exception {
        // disponibiliza o gerenciador do spring pra validar as credenciais no login
        return configuration.getAuthenticationManager();
    }
}
