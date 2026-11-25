package br.edu.ifsp.funxyApp.service;

/* DTOS */
import br.edu.ifsp.funxyApp.dto.auth.*; // * Dtos de resposta e requests

/* REPOSITORIES, MODELS E SERVICES */
import br.edu.ifsp.funxyApp.model.Sessao;
import br.edu.ifsp.funxyApp.model.Usuario;
import br.edu.ifsp.funxyApp.repository.SessaoRepository;
import br.edu.ifsp.funxyApp.repository.UsuarioRepository;
import br.edu.ifsp.funxyApp.security.TokenService;


/* TRATAMENTO DE REQUISIÇÕES, UTILS E ANNOTATIONS  */

import com.auth0.jwt.exceptions.JWTVerificationException;
import jakarta.transaction.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;

//  Cuida de toda a lógica de autenticação do usuário
@Service
public class AuthService {

    private final UsuarioRepository usuarios;
    private final SessaoRepository sessaoRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final UsuarioService usuarioService;


    public AuthService(
            UsuarioRepository usuarios,
            PasswordEncoder passwordEncoder, // Injetado através de setup em ConfigSeguranca
            TokenService tokenService,
            UsuarioService usuarioService,
            SessaoRepository sessaoRepository
    ) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.usuarioService = usuarioService;
        this.sessaoRepository = sessaoRepository;
    }

    public LoginResponseDto login(LoginRequestDto request) {

        //  Checando se o usuário existe no bdd
        Usuario usuario = usuarios.findByEmail(request.email())
                .orElseThrow(() ->
                        new BadCredentialsException("E-mail ou senha inválidos")
                );

        //  Se existir compara a senha com a presente no banco
        if (!passwordEncoder.matches(
                request.senha(), usuario.getSenha())) {
            throw new BadCredentialsException("E-mail ou senha inválidos");
        }

        String refreshToken = tokenService.criarRefreshToken(usuario); // Colocar no bdd o refresh token, mas primeiro
        String acessToken = tokenService.criarAcessToken(usuario);

        //  Gravando sessão no banco
        LocalDateTime agora = LocalDateTime.now(ZoneOffset.UTC);

        Sessao sessao = new Sessao();
        sessao.setUsuario(usuario);
        sessao.setTokenHash(hashToken(refreshToken));
        sessao.setCriadoEm(agora);
        sessao.setExpiraEm(agora.plusHours(720)); // Mesmo prazo do seu refresh token: 30 dias.
        sessaoRepository.save(sessao);

        // Retornando dados da sessão
        UsuarioInicialResponseDto usuarioDados = usuarioService.carregar(usuario.getId());
        System.out.println("RETORNANDO!!!!!!!!!!!!!!!!!!");
        System.out.println(usuarioDados);
        return new LoginResponseDto(acessToken,refreshToken,usuarioDados);
    }

    //  Registro
    public  RegistroResponseDto registro(RegistroRequestDto request){
        String nome = request.nome();
        String email = request.email();
        String senha = request.senha();

        if (usuarios.findByEmail(email).isPresent()){
            return new RegistroResponseDto(false,"E-mail em uso");
        }

        if (usuarios.findByNome(nome).isPresent()){
            return new RegistroResponseDto(false,"Nome em uso");
        }

        //  Registrando o usuário no BDD
        Usuario usuarioNovo = new Usuario();
        usuarioNovo.setNome(nome);
        usuarioNovo.setEmail(email);
        usuarioNovo.setSenha(passwordEncoder.encode(senha)); // criptografa a senha com o passwordEncoder

        usuarios.save(usuarioNovo);


        return new RegistroResponseDto(true,"Conta criada!");
    }


    @Transactional
    public TokensResponseDto atualizarTokens(RefreshRequestDto request) {
        String recebido = request.refreshToken(); // recebe o refresh pra revalidação dos tokens

        // Verifica assinatura, validade e tipo usando SEU método existente.
        Long usuarioId;
        try {
            usuarioId = tokenService.obterIdUsuarioRefresh(recebido);
        } catch (JWTVerificationException | NumberFormatException e) {
            throw refreshInvalido(); // nesse caso, não foi possível obter o id du usuário pelo token
        }

        //  Confere se esse ainda é o refresh atual da sessão.
        Sessao sessao = sessaoRepository.findByTokenHash(hashToken(recebido))
                .orElseThrow(this::refreshInvalido);

        if (sessao.getRevogadoEm() != null
                || !sessao.getExpiraEm().isAfter(LocalDateTime.now(ZoneOffset.UTC))
                || !usuarioId.equals(sessao.getUsuario().getId())) {
            throw refreshInvalido(); // se a sessão ja estiver revogada, ou já estiver expirada, ou os ids passados não coincidem, é inválido
        }

        //  Gera o novo par e substitui o hash antigo no banco.
        Usuario usuario = sessao.getUsuario();
        String novoRefresh = tokenService.criarRefreshToken(usuario);
        String novoAccess = tokenService.criarAcessToken(usuario);

        sessao.setTokenHash(hashToken(novoRefresh));
        sessaoRepository.save(sessao);

        return new TokensResponseDto(novoAccess, novoRefresh);
    }

    private ResponseStatusException refreshInvalido() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Refresh token inválido ou expirado."
        );
    }
    /* Gera um hash do Token passado como argumento para salvar no banco */
    private String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256") // calcula o resultado do hash em bytes
                    .digest(token.getBytes(StandardCharsets.UTF_8)); // passa  o hash pra bytes

            return HexFormat.of().formatHex(hash); // transforma em uma string hexadecimal de 64 caracteres
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível.", e);
        }
    }
}