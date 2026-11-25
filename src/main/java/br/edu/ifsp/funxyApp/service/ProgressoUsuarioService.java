package br.edu.ifsp.funxyApp.service;


/* DTOS */
import br.edu.ifsp.funxyApp.dto.atividade.SalvarProgressoLeituraRequestDto;
import br.edu.ifsp.funxyApp.dto.atividade.SalvarProgressoPraticaRequestDto;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto.AtividadeProgresso;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto.Leitura;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto.Pratica;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto.ProgressoEspecifico;
import br.edu.ifsp.funxyApp.dto.trilha.TrilhaProgressoDto.Tentativa;


/* MODELS, REPOSITORIES E SERVICES */
import br.edu.ifsp.funxyApp.model.*;
import br.edu.ifsp.funxyApp.repository.AtividadesRepository;
import br.edu.ifsp.funxyApp.repository.ProgressoLeituraRepository;
import br.edu.ifsp.funxyApp.repository.ProgressoPraticaRepository;
import br.edu.ifsp.funxyApp.repository.UsuarioRepository;

/* TRATAMENTO DE DTOS, UTILS E ANNOTATIONS  */
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.http.HttpStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;



@Service
public class ProgressoUsuarioService {

    private final ProgressoLeituraRepository leituras;
    private final ProgressoPraticaRepository praticas;
    private final UsuarioRepository usuarios;
    private final AtividadesRepository atividades;
    private final ObjectMapper objectMapper;

    public ProgressoUsuarioService(
            ProgressoLeituraRepository leituras,
            ProgressoPraticaRepository praticas,
            UsuarioRepository usuarios,
            AtividadesRepository atividades,
            ObjectMapper objectMapper
    ) {
        this.leituras = leituras;
        this.praticas = praticas;
        this.usuarios = usuarios;
        this.atividades = atividades;
        this.objectMapper = objectMapper;
    }


    @Transactional(readOnly = true)
    public List<TrilhaProgressoDto> buscarTrilhas(Long usuarioId) {
        Map<Long, Map<Long, List<Tentativa>>> porTrilha = new TreeMap<>(); /* Tree map para garantir que os resultados serão ordenados pelo id deles*/
        Map<Long, String> tiposPorAtividade = new HashMap<>();

        for (ProgressoLeitura progresso : leituras.findByUsuario_Id(usuarioId)) {
            tiposPorAtividade.put(progresso.getAtividade().getId(), "leitura");  // monta a tentativa com os dados do progresso e a página atual
            Tentativa tentativa = montarTentativa(
                    progresso,
                    new Leitura(progresso.getPaginaAtual())
            );

            adicionarTentativa(porTrilha, progresso.getAtividade(), tentativa);
        }

        for (ProgressoPratica progresso : praticas.findByUsuario_Id(usuarioId)) {
            tiposPorAtividade.put(progresso.getAtividade().getId(), "pratica");
            Tentativa tentativa = montarTentativaPratica(progresso);
            adicionarTentativa(porTrilha, progresso.getAtividade(), tentativa);
        }

        // Define a ordem das tentativas dentro de cada atividade

        Comparator<Tentativa> porStatusEConclusao = Comparator
                .comparing(Tentativa::status) // primeiro por status
                .thenComparing(
                        Tentativa::concluidaEm, // depois por data de conclusao
                        Comparator.nullsLast(Comparator.reverseOrder()) // tentativas sem data de conclusão fica no fim
                )
                .thenComparing(Tentativa::progressoId, Comparator.reverseOrder());// Se os dois empatarem, criterio é por id

        List<TrilhaProgressoDto> resultado = new ArrayList<>();

        //  para cada ID de trilha recebe o mapa de atividades daquela trilha
        porTrilha.forEach((trilhaId, porAtividade) -> {
            List<AtividadeProgresso> fases = new ArrayList<>();

            porAtividade.forEach((atividadeId, tentativas) -> {
                tentativas.sort(porStatusEConclusao);
                // Busca o tipo usando o ID da atividade.
                String tipo = tiposPorAtividade.get(atividadeId);
                fases.add(new AtividadeProgresso(atividadeId, tipo, tentativas));
            });

            resultado.add(new TrilhaProgressoDto(trilhaId, fases));
        });

        return resultado;
    }

    @Transactional
    public Tentativa salvarPratica(
            Long usuarioId,
            Long atividadeId,
            SalvarProgressoPraticaRequestDto request
    ) {
        Usuario usuario = usuarios.buscarParaSalvarProgresso(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Usuário não encontrado."
                ));

        // usa o UUID pra saber se é uma tentativa nova ou se já foi salva antes
        Optional<ProgressoPratica> existente =
                praticas.findByUsuario_IdAndTentativaUuid(
                        usuarioId, request.tentativaUuid()
                );

        ProgressoPratica progresso;

        if (existente.isPresent()) {
            progresso = existente.get();

            // cada tentativa pertence a uma atividade só
            if (!atividadeId.equals(progresso.getAtividade().getId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Essa tentativa pertence a outra atividade."
                );
            }

            if (progresso.getDatetimeConclusao() != null) {
                // se a conclusão já foi salva, devolve a mesma tentativa
                return montarTentativaPratica(progresso);
            }
        } else {
            AtividadePratica pratica = buscarAtividadePratica(atividadeId);
            validarSalvamentoPratica(usuarioId, pratica);

            // se essa prática já tem uma tentativa aberta, tem que retomar ela
            if (praticas.findByUsuario_IdAndAtividade_IdAndDatetimeConclusaoIsNull(
                    usuarioId, atividadeId
            ).isPresent()) {
                System.out.println(" Esta prática já tem uma tentativa aberta. Retome essa tentativa.");
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Esta prática já tem uma tentativa aberta. Retome essa tentativa."
                );
            }

            progresso = new ProgressoPratica(usuario, pratica, request.tentativaUuid());
        }

        aplicarEstado(progresso, request);

        // status true conclui a tentativa, false só salva o estado atual
        if (request.status()) {
            progresso.concluir();
        }

        ProgressoPratica save = praticas.save(progresso);

        return montarTentativaPratica(save);
    }

    private AtividadePratica buscarAtividadePratica(Long atividadeId) {
        Atividades atividade = atividades.findById(atividadeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Atividade não encontrada."
                ));

        if (!(atividade instanceof AtividadePratica pratica)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Essa atividade não é prática."
            );
        }

        return pratica;
    }

    private void validarSalvamentoPratica(
            Long usuarioId,
            AtividadePratica pratica
    ) {
        Long trilhaId = pratica.getIdTrilha();
        Integer numeroAtual = pratica.getNumeroAtividade();

        Optional<Integer> anterior =
                atividades.buscarNumeroPraticaAnterior(trilhaId, numeroAtual);

        // Aaprimeira prática da trilha não exige conclusão anterior
        if (anterior.isEmpty()) {
            return;
        }

        int numeroAnterior = anterior.get();

        // checa se voce concluiu a pratica anterior pra realizar a atual
        if (!praticas.concluiuPratica(usuarioId, trilhaId, numeroAnterior)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conclua a prática " + numeroAnterior
                            + " antes de salvar a prática " + numeroAtual + "."
            );
        }
    }

    private void aplicarEstado(
            ProgressoPratica progresso,
            SalvarProgressoPraticaRequestDto request
    ) {
        // as listas são salvas como texto JSON no banco
        progresso.atualizarEstado(
                request.listaFuncoes().toString(),
                request.listaDominios().toString(),
                request.movimentos()
        );
    }

    private Tentativa montarTentativaPratica(ProgressoPratica progresso) {
        // converte as listas salvas como texto de volta pra arrays JSON no DTO
        Pratica dadosPratica = new Pratica(
                lerLista(progresso.getListaFuncoes()),
                lerLista(progresso.getListaDominios()),
                progresso.getMovimentos(),
                progresso.getTentativaUuid()
        );

        return montarTentativa(progresso, dadosPratica);
    }

    private ArrayNode lerLista(String json) {
        try {
            return objectMapper.readValue(json, ArrayNode.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "O progresso salvo contém uma lista JSON inválida.", e
            );
        }
    }

    private Tentativa montarTentativa(
            Progresso progresso,
            ProgressoEspecifico progressoEspecifico
    ) {
        LocalDateTime concluidaEm = progresso.getDatetimeConclusao();

        return new Tentativa(
                progresso.getId(),
                concluidaEm != null, // se tem data de conclusão, o status fica true
                concluidaEm,
                progressoEspecifico
        );
    }

    private void adicionarTentativa(
            Map<Long, Map<Long, List<Tentativa>>> porTrilha,
            Atividades atividade,
            Tentativa tentativa
    ) {
        // cria o mapa da trilha e a lista da atividade só se ainda não existirem
        porTrilha
                .computeIfAbsent(atividade.getIdTrilha(), id -> new TreeMap<>())
                .computeIfAbsent(atividade.getId(), id -> new ArrayList<>())
                .add(tentativa);
    }

    @Transactional
    public TrilhaProgressoDto.Tentativa salvarLeitura(
            Long usuarioId,
            Long atividadeId,
            SalvarProgressoLeituraRequestDto request
    ) {
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário não encontrado."
                ));

        Atividades atividade = atividades.findById(atividadeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Atividade não encontrada."
                ));

        if (!(atividade instanceof AtividadeLeitura leitura)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Essa atividade não é de leitura."
            );
        }

        // na leitura pega a tentativa aberta com maior ID ou cria uma nova
        ProgressoLeitura progresso = leituras
                .findFirstByUsuario_IdAndAtividade_IdAndDatetimeConclusaoIsNullOrderByIdDesc(
                        usuarioId,
                        atividadeId
                )
                .orElseGet(() -> new ProgressoLeitura(usuario, leitura));

        progresso.setPaginaAtual(request.paginaAtual());

        // o próprio model preenche a data e marca o status como true
        if (Boolean.TRUE.equals(request.status())) {
            progresso.concluir();
        }

        ProgressoLeitura salvo = leituras.save(progresso);

        return new TrilhaProgressoDto.Tentativa(
                salvo.getId(),
                Boolean.TRUE.equals(salvo.getAtividadeConcluida()),
                salvo.getDatetimeConclusao(),
                new TrilhaProgressoDto.Leitura(salvo.getPaginaAtual())
        );
    }
}