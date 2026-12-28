package com.teilon.financeiro.service;

import com.teilon.financeiro.dto.ConfirmarTransacaoRequest;
import com.teilon.financeiro.dto.ExtratoUploadResponse;
import com.teilon.financeiro.dto.PreviewItemResponse;
import com.teilon.financeiro.dto.TransacaoDuplicadaResponse;
import com.teilon.financeiro.dto.TransacaoPendenteResponse;
import com.teilon.financeiro.model.*;
import com.teilon.financeiro.repository.*;
import com.teilon.financeiro.service.parser.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ExtratoService {

    private static final Logger log = LoggerFactory.getLogger(ExtratoService.class);
    private static final int CHAVE_MIN_LENGTH = 8;

    private final OfxParser ofxParser;
    private final CsvInterParser csvInterParser;
    private final CsvC6Parser csvC6Parser;
    private final CsvNubankParser csvNubankParser;
    private final CsvCaixaParser csvCaixaParser;
    private final CsvBradescoParser csvBradescoParser;
    private final CsvBBParser csvBBParser;
    private final CategorizadorAutomatico categorizador;
    private final DetectorDuplicatas detectorDuplicatas;

    private final ExtratoBrutoRepository extratoRepository;
    private final TransacaoPendenteRepository transacaoPendenteRepository;
    private final CategoriaRepository categoriaRepository;
    private final LancamentoRepository lancamentoRepository;
    private final RegraCategorizacaoRepository regraRepository;
    private final UsuarioService usuarioService;

    @Transactional
    public ExtratoUploadResponse importar(MultipartFile file, FormatoExtrato formato) {
        Usuario usuario = usuarioService.getAutenticado();

        List<TransacaoImportada> importadas;
        try {
            importadas = switch (formato) {
                case OFX -> ofxParser.parse(file);
                case CSV_INTER -> csvInterParser.parse(file);
                case CSV_C6 -> csvC6Parser.parse(file);
                case CSV_NUBANK -> csvNubankParser.parse(file);
                case CSV_CAIXA -> csvCaixaParser.parse(file);
                case CSV_BRADESCO -> csvBradescoParser.parse(file);
                case CSV_BB -> csvBBParser.parse(file);
            };
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Erro ao processar arquivo: " + e.getMessage());
        }

        if (importadas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Nenhuma transação encontrada no arquivo. Verifique o formato selecionado.");
        }

        // Pula o que já foi importado antes. Comparamos só dentro do intervalo de
        // datas do arquivo: fora dele não existe duplicata possível.
        LocalDate menorData = importadas.stream().map(TransacaoImportada::data)
                .min(LocalDate::compareTo).orElseThrow();
        LocalDate maiorData = importadas.stream().map(TransacaoImportada::data)
                .max(LocalDate::compareTo).orElseThrow();
        List<TransacaoPendente> jaImportadas = transacaoPendenteRepository
                .findAllByUsuarioAndDataBetween(usuario, menorData, maiorData);

        DetectorDuplicatas.Resultado separadas = detectorDuplicatas.separar(importadas, jaImportadas);
        List<TransacaoImportada> novas = separadas.novas();
        List<TransacaoDuplicadaResponse> duplicadas = separadas.duplicadas().stream()
                .map(TransacaoDuplicadaResponse::of).toList();

        if (!duplicadas.isEmpty()) {
            log.info("Extrato '{}': {} de {} transações já estavam importadas e foram puladas",
                    file.getOriginalFilename(), duplicadas.size(), importadas.size());
        }

        // Arquivo inteiro repetido não vira registro de extrato: não teria nenhuma
        // transação ligada a ele e só acumularia linha vazia a cada tentativa.
        if (novas.isEmpty()) {
            return new ExtratoUploadResponse(null, file.getOriginalFilename(), formato.name(),
                    importadas.size(), 0, duplicadas.size(), List.of(), duplicadas);
        }

        ExtratoBruto extrato = extratoRepository.save(ExtratoBruto.builder()
                .nomeArquivo(file.getOriginalFilename())
                .formato(formato)
                .dataImportacao(LocalDateTime.now())
                .usuario(usuario)
                .build());

        List<Categoria> todasCategorias = categoriaRepository.findAllByUsuario(usuario);
        List<RegraCategorizacao> regrasUsuario = regraRepository.findAllByUsuario(usuario);

        List<TransacaoPendente> todasPendentes = new ArrayList<>();
        List<Lancamento> autoLancamentos = new ArrayList<>();

        for (TransacaoImportada t : novas) {
            boolean transferencia = categorizador.ehPossivelTransferencia(t.descricao());

            // Possível transferência entre contas próprias → vai para PENDENTE com flag,
            // sem categoria sugerida, para o usuário decidir confirmar ou ignorar
            if (transferencia) {
                todasPendentes.add(TransacaoPendente.builder()
                        .descricao(t.descricao())
                        .valor(t.valor())
                        .data(t.data())
                        .tipo(t.tipo())
                        .fitid(t.fitid())
                        .extrato(extrato)
                        .usuario(usuario)
                        .status(StatusTransacao.PENDENTE)
                        .possivelTransferencia(true)
                        .build());
                continue;
            }

            Categoria sugerida = categorizador
                    .sugerir(t.descricao(), t.tipo(), todasCategorias, regrasUsuario)
                    .orElse(null);

            TransacaoPendente pendente = TransacaoPendente.builder()
                    .descricao(t.descricao())
                    .valor(t.valor())
                    .data(t.data())
                    .tipo(t.tipo())
                    .fitid(t.fitid())
                    .extrato(extrato)
                    .usuario(usuario)
                    .categoriaSugerida(sugerida)
                    .status(sugerida != null ? StatusTransacao.CONFIRMADA : StatusTransacao.PENDENTE)
                    .build();

            if (sugerida != null) {
                Lancamento lancamento = Lancamento.builder()
                        .descricao(t.descricao())
                        .valor(t.valor())
                        .data(t.data())
                        .tipo(t.tipo())
                        .categoria(sugerida)
                        .usuario(usuario)
                        .build();
                autoLancamentos.add(lancamento);
                todasPendentes.add(pendente);
            } else {
                todasPendentes.add(pendente);
            }
        }

        // Salva lançamentos automáticos e associa às pendentes
        if (!autoLancamentos.isEmpty()) {
            lancamentoRepository.saveAll(autoLancamentos);
            int idx = 0;
            for (TransacaoPendente p : todasPendentes) {
                if (p.getStatus() == StatusTransacao.CONFIRMADA) {
                    p.setLancamento(autoLancamentos.get(idx++));
                }
            }
        }

        transacaoPendenteRepository.saveAll(todasPendentes);

        // Retorna somente as que ficaram pendentes para o usuário resolver
        List<TransacaoPendenteResponse> responses = todasPendentes.stream()
                .filter(p -> p.getStatus() == StatusTransacao.PENDENTE)
                .map(TransacaoPendenteResponse::of)
                .toList();

        return new ExtratoUploadResponse(
                extrato.getId(),
                extrato.getNomeArquivo(),
                extrato.getFormato().name(),
                importadas.size(),
                autoLancamentos.size(),
                duplicadas.size(),
                responses,
                duplicadas
        );
    }

    public List<TransacaoPendenteResponse> listarPendentes() {
        Usuario usuario = usuarioService.getAutenticado();
        return transacaoPendenteRepository
                .findAllByUsuarioAndStatus(usuario, StatusTransacao.PENDENTE)
                .stream()
                .map(TransacaoPendenteResponse::of)
                .toList();
    }

    @Transactional
    public void confirmar(Long id, ConfirmarTransacaoRequest request) {
        Usuario usuario = usuarioService.getAutenticado();

        TransacaoPendente transacao = transacaoPendenteRepository
                .findByIdAndUsuario(id, usuario)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transação não encontrada"));

        if (transacao.getStatus() != StatusTransacao.PENDENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Transação já foi " + transacao.getStatus().name().toLowerCase());
        }

        Categoria categoria = categoriaRepository
                .findByIdAndUsuario(request.categoriaId(), usuario)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoria não encontrada"));

        Lancamento lancamento = lancamentoRepository.save(Lancamento.builder()
                .descricao(transacao.getDescricao())
                .valor(transacao.getValor())
                .data(transacao.getData())
                .tipo(transacao.getTipo())
                .categoria(categoria)
                .usuario(usuario)
                .build());

        transacao.setStatus(StatusTransacao.CONFIRMADA);
        transacao.setLancamento(lancamento);
        transacaoPendenteRepository.save(transacao);

        // Aprende: salva/atualiza regra para essa descrição
        String chave = normalizarChave(transacao.getDescricao());
        if (!chave.isBlank()) {
            regraRepository.findByChaveAndUsuario(chave, usuario).ifPresentOrElse(
                regra -> { regra.setCategoria(categoria); regraRepository.save(regra); },
                () -> regraRepository.save(RegraCategorizacao.builder()
                        .chave(chave).categoria(categoria).usuario(usuario).build())
            );

            // Aplica a nova regra em todas as pendentes restantes cuja descrição é claramente relacionada.
            // Exige tamanho mínimo na chave pra não propagar categoria com base em palavra curta/genérica
            // (ex.: "pix", "compra") que várias transações não relacionadas compartilham.
            List<TransacaoPendente> outrasPendentes = transacaoPendenteRepository
                    .findAllByUsuarioAndStatus(usuario, StatusTransacao.PENDENTE);

            List<Lancamento> novosLancamentos = new ArrayList<>();
            for (TransacaoPendente p : outrasPendentes) {
                if (p.getId().equals(id)) continue;
                String chaveP = normalizarChave(p.getDescricao());
                if (chave.length() < CHAVE_MIN_LENGTH || chaveP.length() < CHAVE_MIN_LENGTH) continue;
                if (!chaveP.contains(chave) && !chave.contains(chaveP)) continue;

                Lancamento l = Lancamento.builder()
                        .descricao(p.getDescricao())
                        .valor(p.getValor())
                        .data(p.getData())
                        .tipo(p.getTipo())
                        .categoria(categoria)
                        .usuario(usuario)
                        .build();
                novosLancamentos.add(l);
                p.setCategoriaSugerida(categoria);
                p.setStatus(StatusTransacao.CONFIRMADA);
            }

            if (!novosLancamentos.isEmpty()) {
                lancamentoRepository.saveAll(novosLancamentos);
                int idx = 0;
                for (TransacaoPendente p : outrasPendentes) {
                    if (p.getStatus() == StatusTransacao.CONFIRMADA && p.getLancamento() == null) {
                        p.setLancamento(novosLancamentos.get(idx++));
                    }
                }
                transacaoPendenteRepository.saveAll(outrasPendentes);
            }
        }
    }

    @Transactional
    public void confirmarLote(List<Map<String, Long>> itens) {
        List<Long> falhas = new ArrayList<>();
        for (Map<String, Long> item : itens) {
            Long id = item.get("id");
            try {
                confirmar(id, new ConfirmarTransacaoRequest(item.get("categoriaId")));
            } catch (ResponseStatusException ex) {
                // CONFLICT = já foi confirmada (ex: pelo aprendizado automático de outra do lote) — ok
                if (ex.getStatusCode() == HttpStatus.CONFLICT) {
                    log.debug("Transação id={} já confirmada pelo aprendizado automático — ok", id);
                } else {
                    falhas.add(id);
                    log.warn("Falha ao confirmar transação id={}: {}", id, ex.getMessage());
                }
            } catch (Exception ex) {
                falhas.add(id);
                log.warn("Falha ao confirmar transação id={}: {}", id, ex.getMessage());
            }
        }
        if (!falhas.isEmpty()) {
            throw new IllegalStateException("Falha ao confirmar " + falhas.size() + " transação(ões): IDs " + falhas);
        }
    }

    /** Normaliza a descrição para usar como chave de aprendizado. */
    private String normalizarChave(String descricao) {
        if (descricao == null) return "";
        return descricao.toLowerCase()
                .replace("ã", "a").replace("â", "a").replace("á", "a").replace("à", "a")
                .replace("ç", "c").replace("é", "e").replace("ê", "e")
                .replace("í", "i").replace("ó", "o").replace("ô", "o").replace("ú", "u")
                .replaceAll("\\s+", " ").trim();
    }

    @Transactional
    public void ignorar(Long id) {
        Usuario usuario = usuarioService.getAutenticado();

        TransacaoPendente transacao = transacaoPendenteRepository
                .findByIdAndUsuario(id, usuario)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transação não encontrada"));

        if (transacao.getStatus() != StatusTransacao.PENDENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Transação já foi " + transacao.getStatus().name().toLowerCase());
        }

        transacao.setStatus(StatusTransacao.IGNORADA);
        transacaoPendenteRepository.save(transacao);
    }

    public List<PreviewItemResponse> preview(MultipartFile file, FormatoExtrato formato) {
        Usuario usuario = usuarioService.getAutenticado();
        List<TransacaoImportada> importadas;
        try {
            importadas = switch (formato) {
                case OFX -> ofxParser.parse(file);
                case CSV_INTER -> csvInterParser.parse(file);
                case CSV_C6 -> csvC6Parser.parse(file);
                case CSV_NUBANK -> csvNubankParser.parse(file);
                case CSV_CAIXA -> csvCaixaParser.parse(file);
                case CSV_BRADESCO -> csvBradescoParser.parse(file);
                case CSV_BB -> csvBBParser.parse(file);
            };
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Erro ao processar arquivo: " + e.getMessage());
        }
        List<Categoria> cats = categoriaRepository.findAllByUsuario(usuario);
        List<RegraCategorizacao> regras = regraRepository.findAllByUsuario(usuario);
        return importadas.stream().map(t -> {
            boolean transferencia = categorizador.ehPossivelTransferencia(t.descricao());
            Categoria sugerida = transferencia ? null :
                    categorizador.sugerir(t.descricao(), t.tipo(), cats, regras).orElse(null);
            return new PreviewItemResponse(
                    t.descricao(), t.valor(), t.data(), t.tipo().name(),
                    sugerida != null ? sugerida.getId() : null,
                    sugerida != null ? sugerida.getNome() : null,
                    false,
                    transferencia
            );
        }).toList();
    }
}
