package br.edu.ifsp.funxyApp.service;

/* DTOS */
import br.edu.ifsp.funxyApp.dto.auth.UsuarioInicialResponseDto;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto;
import br.edu.ifsp.funxyApp.dto.jogo.NomeUsuarioDto;
import br.edu.ifsp.funxyApp.dto.jogo.SalvarConfiguracaoRequestDto;
import br.edu.ifsp.funxyApp.dto.usuario.AtualizarMoedasRequestDto;
import br.edu.ifsp.funxyApp.dto.usuario.AtualizarXpRequestDto;

/* MODELS, REPOSITORIES E SERVICES */
import br.edu.ifsp.funxyApp.model.Usuario;
import br.edu.ifsp.funxyApp.model.Configuracao;
import br.edu.ifsp.funxyApp.model.UsuarioFoto;
import br.edu.ifsp.funxyApp.repository.*;
/* TRATAMENTO DE REQUISIÇÕES, UTILS E ANNOTATIONS  */
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;


import java.util.Base64;
import java.util.List;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final ConfiguracaoRepository configuracoes;
    private final InventarioRepository inventarios;
    private final ConquistaUsuarioAcessaRepository conquistas;
    private final UsuarioFotoRepository fotos;
    // Services

    private final ProgressoUsuarioService progressoUsuarioService;

    public UsuarioService(
            UsuarioRepository usuarios,
            ConfiguracaoRepository configuracoes,
            InventarioRepository inventarios,
            ConquistaUsuarioAcessaRepository conquistas,
            ProgressoUsuarioService progressoUsuarioService,
            UsuarioFotoRepository fotos
    ) {
        this.usuarios = usuarios;
        this.configuracoes = configuracoes;
        this.inventarios = inventarios;
        this.conquistas = conquistas;
        this.progressoUsuarioService = progressoUsuarioService;
        this.fotos = fotos; /* Foto de perfil do usuário */
    }

    // Sobrecarga de método permite que chamar a função tanto pelo id do usuario, ou objeto do usuario
    @Transactional(readOnly = true)
    public UsuarioInicialResponseDto carregar(Long usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário não encontrado."
                ));

        return carregar(usuario);
    }


    // Checar UsuarioInicialResponseDto para estrutura da resposta
    @Transactional(readOnly = true)
    public UsuarioInicialResponseDto carregar(Usuario usuario) {

        var perfil = new UsuarioInicialResponseDto.Perfil(
                usuario.getId(),
                usuario.getNome(),
                usuario.getEmail(),
                usuario.getSequencia(),
                usuario.getMoedas(),
                usuario.getXp()
        );

        Long usuarioId = usuario.getId();
        var configuracao = configuracoes.findByUsuario_Id(usuarioId)
                .map(config -> new UsuarioInicialResponseDto.Preferencias(
                        nomeEnum(config.getTema()),
                        config.getIdioma(),
                        config.getNotificacao()
                ))
                .orElse(null);

        var itens = inventarios.findByUsuario_IdOrderByIdAsc(usuarioId)
                .stream()
                .map(registro -> {
                    var item = registro.getItem();

                    return new UsuarioInicialResponseDto.ItemInventario(
                            registro.getId(),
                            item.getId(),
                            item.getDescricao(),
                            item.getMetadados(),
                            nomeEnum(item.getTipo()),
                            nomeEnum(item.getEstilo()),
                            registro.getEquipado()
                    );
                })
                .toList();

        // ordena as conquistas por ordem de obtenção
        var desbloqueadas = conquistas.findByUsuario_IdOrderByDataDesc(usuarioId)
                .stream()
                .map(registro -> new UsuarioInicialResponseDto.ConquistaDesbloqueada(
                        registro.getConquista().getId(),
                        registro.getData()
                ))
                .toList();

        // retorna as trilhas do jogador
        List<TrilhaProgressoDto> trilhas =
                progressoUsuarioService.buscarTrilhas(usuario.getId());

        return new UsuarioInicialResponseDto(
                perfil,
                configuracao,
                itens,
                desbloqueadas,
                trilhas
        );
    }

    // retorna o "nome" de um enum ( string )
    private static String nomeEnum(Enum<?> valor) {
        return valor == null ? null : valor.name();
    }

    // ALTERAÇÃO DOS DADOS DO JOGADOR
    @Transactional
    public NomeUsuarioDto alterarNome(Long usuarioId, NomeUsuarioDto request) {
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Usuário não encontrado."
                ));

        boolean nomeEmUso = usuarios.findByNome(request.nome())
                .filter(outro -> !outro.getId().equals(usuarioId))
                .isPresent();

        if (nomeEmUso) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nome em uso.");
        }

        usuario.setNome(request.nome());
        usuarios.save(usuario);

        return new NomeUsuarioDto(usuario.getNome());
    }

    @Transactional
    public UsuarioInicialResponseDto.Preferencias salvarConfiguracao(
            Long usuarioId,
            SalvarConfiguracaoRequestDto request
    ) {
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Usuário não encontrado."
                ));

        Configuracao config = configuracoes.findByUsuario_Id(usuarioId)
                .orElseGet(Configuracao::new); // Cria uma nova configuracao se não existir

        config.setUsuario(usuario);
        config.setTema(request.tema());
        config.setIdioma(request.idioma().trim());
        config.setNotificacao(request.notificacao());

        configuracoes.save(config);

        return new UsuarioInicialResponseDto.Preferencias(
                nomeEnum(config.getTema()),
                config.getIdioma(),
                config.getNotificacao()
        );
    }

    // Busca somente os dados da tabela Usuario.
    @Transactional(readOnly = true)
    public UsuarioInicialResponseDto.Perfil buscarPerfil(Long usuarioId) {
        Usuario usuario = buscarUsuarioOuFalhar(usuarioId);
        return montarPerfil(usuario);
    }

    // Substitui o saldo de moedas pelo total informado.
    @Transactional
    public UsuarioInicialResponseDto.Perfil atualizarMoedas(
            Long usuarioId,
            AtualizarMoedasRequestDto request
    ) {
        Usuario usuario = buscarUsuarioOuFalhar(usuarioId);

        usuario.setMoedas(request.moedas());
        usuarios.save(usuario);

        return montarPerfil(usuario);
    }

    // Substitui o XP pelo total informado.
    @Transactional
    public UsuarioInicialResponseDto.Perfil atualizarXp(
            Long usuarioId,
            AtualizarXpRequestDto request
    ) {
        Usuario usuario = buscarUsuarioOuFalhar(usuarioId);

        usuario.setXp(request.xp());
        usuarios.save(usuario);

        return montarPerfil(usuario);
    }

    // Centraliza a busca usada pelos três métodos.
    private Usuario buscarUsuarioOuFalhar(Long usuarioId) {
        return usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário não encontrado."
                ));
    }

    // Monta somente os dados que serão enviados ao cliente.
    private UsuarioInicialResponseDto.Perfil montarPerfil(Usuario usuario) {
        return new UsuarioInicialResponseDto.Perfil(
                usuario.getId(),
                usuario.getNome(),
                usuario.getEmail(),
                usuario.getSequencia(),
                usuario.getMoedas(),
                usuario.getXp()
        );
    }

    // Salva a foto do usuário no banco ( recebe em formato de bytes)
    @Transactional
    public void salvarFoto(Long usuarioId, byte[] conteudo) {
        if (conteudo.length == 0) { // lenght 0 = sem bytes /sem foto
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A imagem está vazia."
            );
        }

        Usuario usuario = buscarUsuarioOuFalhar(usuarioId);

        UsuarioFoto foto = fotos.findById(usuarioId)
                .orElseGet(() -> new UsuarioFoto(
                        usuario,
                        conteudo,
                        MediaType.IMAGE_PNG_VALUE // importante definir
                ));

        foto.setConteudo(conteudo);
        foto.setTipoConteudo(MediaType.IMAGE_PNG_VALUE);

        fotos.save(foto);
    }

    // busca a foto de perfil do usuario
    @Transactional(readOnly = true)
    public byte[] buscarFoto(Long usuarioId) {
        return fotos.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário sem foto de perfil."
                ))
                .getConteudo();
    }

    // Refatorar em futura atualização (buscar foto faz algo semelhante, mas não trata erro )
    @Transactional(readOnly = true)
    public String buscarFotoParaRanking(Long usuarioId) {
        return fotos.findById(usuarioId)
                .map(foto -> {
                    byte[] conteudo = foto.getConteudo();
                    // Verifica se o conteúdo existe e não está vazio para evitar erros
                    if (conteudo != null && conteudo.length > 0) {
                        return Base64.getEncoder().encodeToString(conteudo);
                    }
                    return null; // Retorna null se não houver foto
                })
                .orElse(null);
    }

    // Retira o registro do bdd
    @Transactional
    public void removerFoto(Long usuarioId) {
        // O ID da foto é o próprio ID do usuário.
        fotos.findById(usuarioId).ifPresent(fotos::delete);
    }
}