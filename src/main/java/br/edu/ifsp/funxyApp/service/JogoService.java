package br.edu.ifsp.funxyApp.service;

/* DTOS */
import br.edu.ifsp.funxyApp.dto.jogo.JogoResponseDto;
import br.edu.ifsp.funxyApp.dto.jogo.RankingJogadorDto;
import br.edu.ifsp.funxyApp.dto.jogo.RankingJogadoresFotoDto;

/* MODELS E REPOSITORIES */
import br.edu.ifsp.funxyApp.model.*;
import br.edu.ifsp.funxyApp.repository.*;

/* TRATAMENTO DE DTOS, UTILS E ANNOTATIONS  */
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class JogoService {

    private final AtividadesRepository atividades;
    private final ConquistasRepository conquistas;
    private final UsuarioRepository usuarios;
    private final ItensRepository itens;
    private final ObjectMapper objectMapper;
    private final UsuarioFotoRepository fotos;

    public JogoService(
            AtividadesRepository atividades,
            ConquistasRepository conquistas,
            UsuarioRepository usuarios,
            ItensRepository itens,
            ObjectMapper objectMapper,
            UsuarioFotoRepository fotos
    ) {
        this.atividades = atividades;
        this.conquistas = conquistas;
        this.itens = itens;
        this.objectMapper = objectMapper;
        this.usuarios = usuarios;
        this.fotos = fotos;
    }

    // Dto de resposta padrão ao chamar a rota /GET jogos no controller
    public JogoResponseDto carregarTudo() {
        return new JogoResponseDto(
                buscarTrilhas(),
                buscarConquistas(),
                buscarItens()
        );
    }

    // Busca as trilhas existentes no jogo e formata estrutura para retorno em JogoResponseDto.Trilha
    public List<JogoResponseDto.Trilha> buscarTrilhas() {
        Map<Long, List<JogoResponseDto.Atividade>> atividadesPorTrilha =
                new LinkedHashMap<>();

        for (Atividades atividade :
                atividades.findAllByOrderByTrilha_IdAscNumeroAtividadeAsc()) { // ordena por id da trilha e numero da atividade na trilha

            Long trilhaId = atividade.getIdTrilha();

            atividadesPorTrilha
                    .computeIfAbsent(trilhaId, id -> new ArrayList<>())
                    .add(montarAtividade(atividade)); // Adiciona a atividade na trilha, ou gera nova chave se não existir
        }

        return atividadesPorTrilha.entrySet() // percorre chaves e valores do linkedhashmap
                .stream()
                .map(grupo -> new JogoResponseDto.Trilha(
                        grupo.getKey(),
                        grupo.getValue()
                ))
                .toList();
    }

    // Buscas as conquistas do jogo
    public List<JogoResponseDto.Conquista> buscarConquistas() {
        return conquistas.findAll(Sort.by("id"))
                .stream()
                .map(conquista -> new JogoResponseDto.Conquista(
                        conquista.getId(),
                        conquista.getNome(),
                        conquista.getDescricao(),
                        nomeEnum(conquista.getTipo()),
                        conquista.getValorCondicao()
                ))
                .toList();
    }
    //  Busca os itens do jogo
    public List<JogoResponseDto.Item> buscarItens() {
        return itens.findAll(Sort.by("id"))
                .stream()
                .map(this::montarItem)
                .toList();
    }

    // Converte o JSON do atributo "colisoes" da entidade AtividadePratica em um JsonNode (no banco é salvo como String, por isso é necessário a conversão)
    private ArrayNode converterColisoes(String json) {
        try {
            JsonNode dados = objectMapper.readTree(json);

            if (!(dados instanceof ArrayNode array)) {
                throw new IllegalStateException(
                        "As colisões da atividade devem ser um array JSON."
                );
            }

            return array;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "As colisões da atividade contêm um JSON inválido.", e
            );
        }
    }

    // Monta a atividade ( junta as informações de Atividade + informações de AtividadePratica ou AtividadeLeitura
    private JogoResponseDto.Atividade montarAtividade(Atividades atividade) {
        JogoResponseDto.ConteudoAtividade conteudo;

        if (atividade instanceof AtividadeLeitura leitura) {
            conteudo = new JogoResponseDto.Leitura(
                    leitura.getTexto(),
                    leitura.getImagens()
            );
        } else if (atividade instanceof AtividadePratica pratica) {
            conteudo = new JogoResponseDto.Pratica(
                    pratica.getMediaMovimentos(),
                    converterColisoes(pratica.getColisoesMalha())
            );
        } else {
            throw new IllegalStateException(
                    "Atividade sem especialização de leitura ou prática: "
                            + atividade.getId()
            );
        }

        return new JogoResponseDto.Atividade(
                atividade.getId(),
                atividade.getNumeroAtividade(),
                atividade.getTitulo(),
                atividade.getDescricao(),
                nomeEnum(atividade.getTipo()),
                atividade.getXpBase(),
                atividade.getMoedaBase(),
                conteudo
        ); // Monta o DTO de resposta, onde a parte especifica da atividade fica em conteudo ( parte que varia a depender do tipo da atividade)
    }


    // Lógica semelhante ao montar atividade: Monta o item com as informações de Item + informações de ItemLoja ou ItemPasseBatalha
    // (Front não utiliza essa funcionalidade pela falta de um sistema de loja e passe de batalha: backend já tá preparado caso seja implementado futuramente
    private JogoResponseDto.Item montarItem(Itens item) {
        Long valor = null;
        Long xpNecessario = null;

        if (item instanceof ItemLoja loja) {
            valor = loja.getValor();
        } else if (item instanceof ItemPasseBatalha passe) {
            xpNecessario = passe.getXpNecessario();
        }

        return new JogoResponseDto.Item(
                item.getId(),
                item.getDescricao(),
                item.getMetadados(),
                nomeEnum(item.getTipo()),
                nomeEnum(item.getEstilo()),
                valor,
                xpNecessario
        );
    }

    // Retorna os 15 jogadores com maior xp
    public List<RankingJogadorDto> buscarRanking() {
        List<Usuario> jogadores = usuarios.findTop15ByOrderByXpDescIdAsc();
        List<RankingJogadorDto> ranking = new ArrayList<>();

        for (int i = 0; i < jogadores.size(); i++) {
            Usuario usuario = jogadores.get(i);

            ranking.add(new RankingJogadorDto(
                    i + 1,
                    usuario.getId(),
                    usuario.getNome(),
                    usuario.getXp()
            ));
        }

        return ranking;
    }

    // (NÃO OTIMIZADO):  retorna,em forma de bytes, as imagens de perfil dos jogadores que estão no ranking
    public List<RankingJogadoresFotoDto> obterFotosPorIdsEmLote(List<Long> ids) {
        return fotos.findAllById(ids).stream()
                .filter(foto -> foto.getConteudo() != null && foto.getConteudo().length > 0)
                .map(foto -> new RankingJogadoresFotoDto(
                        foto.getId(),
                        Base64.getEncoder().encodeToString(foto.getConteudo())
                ))
                .toList();
    }
    private static String nomeEnum(Enum<?> valor) {
        return valor == null ? null : valor.name();
    }
}
