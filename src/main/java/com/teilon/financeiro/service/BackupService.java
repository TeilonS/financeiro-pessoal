package com.teilon.financeiro.service;

import com.teilon.financeiro.dto.PreviaImportacaoResponse;
import com.teilon.financeiro.model.*;
import com.teilon.financeiro.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class BackupService {

    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarioRepository;
    private final CategoriaRepository categoriaRepository;
    private final LancamentoRepository lancamentoRepository;
    private final OrcamentoMensalRepository orcamentoRepository;
    private final CartaoCreditoRepository cartaoRepository;
    private final FaturaMensalCartaoRepository faturaRepo;
    private final RecorrenciaRepository recorrenciaRepository;
    private final InvestimentoRepository investimentoRepository;
    private final SnapshotMensalRepository snapshotRepository;
    private final ProventoRepository proventoRepository;
    private final RegraCategorizacaoRepository regraRepository;

    public Map<String, Object> exportar() {
        Usuario usuario = usuarioService.getAutenticado();

        List<Map<String, Object>> categorias = categoriaRepository.findAllByUsuario(usuario).stream()
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getId());
                    m.put("nome", c.getNome());
                    m.put("tipo", c.getTipo().name());
                    m.put("cor", c.getCor());
                    m.put("categoriaPaiId", c.getCategoriaPai() != null ? c.getCategoriaPai().getId() : null);
                    return m;
                }).toList();

        List<Map<String, Object>> lancamentos = lancamentoRepository.findAllByUsuario(usuario).stream()
                .map(l -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("descricao", l.getDescricao());
                    m.put("valor", l.getValor());
                    m.put("data", l.getData().toString());
                    m.put("tipo", l.getTipo().name());
                    m.put("categoriaId", l.getCategoria() != null ? l.getCategoria().getId() : null);
                    return m;
                }).toList();

        List<Map<String, Object>> orcamentos = orcamentoRepository.findAllByUsuario(usuario).stream()
                .map(o -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("mes", o.getMes());
                    m.put("ano", o.getAno());
                    m.put("valorLimite", o.getValorLimite());
                    m.put("categoriaId", o.getCategoria().getId());
                    return m;
                }).toList();

        List<Map<String, Object>> cartoes = cartaoRepository.findAllByUsuario(usuario).stream()
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getId());
                    m.put("nome", c.getNome());
                    m.put("limite", c.getLimite());
                    m.put("diaVencimento", c.getDiaVencimento());
                    m.put("cor", c.getCor());
                    return m;
                }).toList();

        List<Map<String, Object>> faturas = faturaRepo.findAllByUsuario(usuario).stream()
                .map(f -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("cartaoId", f.getCartao().getId());
                    m.put("mes", f.getMes());
                    m.put("ano", f.getAno());
                    m.put("valor", f.getValor());
                    return m;
                }).toList();

        List<Map<String, Object>> recorrencias = recorrenciaRepository.findAllByUsuario(usuario).stream()
                .map(r -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("descricao", r.getDescricao());
                    m.put("valor", r.getValor());
                    m.put("tipo", r.getTipo().name());
                    m.put("frequencia", r.getFrequencia().name());
                    m.put("diaReferencia", r.getDiaReferencia());
                    m.put("dataInicio", r.getDataInicio().toString());
                    m.put("dataFim", r.getDataFim() != null ? r.getDataFim().toString() : null);
                    m.put("ativa", r.getAtiva());
                    m.put("categoriaId", r.getCategoria() != null ? r.getCategoria().getId() : null);
                    return m;
                }).toList();

        Map<String, Object> backup = new LinkedHashMap<>();
        List<Map<String, Object>> investimentos = investimentoRepository.findAllByUsuario(usuario).stream()
                .map(i -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", i.getId());
                    m.put("nome", i.getNome());
                    m.put("tipo", i.getTipo().name());
                    m.put("instituicao", i.getInstituicao());
                    m.put("ticker", i.getTicker());
                    m.put("cotas", i.getCotas());
                    m.put("precoUnitario", i.getPrecoUnitario());
                    return m;
                }).toList();

        List<Map<String, Object>> saldosMensais = snapshotRepository.findAllByUsuario(usuario).stream()
                .map(sn -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("investimentoId", sn.getInvestimento().getId());
                    m.put("mes", sn.getMes());
                    m.put("ano", sn.getAno());
                    m.put("valor", sn.getValor());
                    return m;
                }).toList();

        List<Map<String, Object>> proventos = proventoRepository.findByUsuarioOrderByAnoDescMesDesc(usuario).stream()
                .map(pr -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("investimentoId", pr.getInvestimento().getId());
                    m.put("mes", pr.getMes());
                    m.put("ano", pr.getAno());
                    m.put("valor", pr.getValor());
                    return m;
                }).toList();

        List<Map<String, Object>> regras = regraRepository.findAllByUsuario(usuario).stream()
                .map(rg -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("chave", rg.getChave());
                    m.put("categoriaId", rg.getCategoria().getId());
                    return m;
                }).toList();

        // 2.0 trouxe investimentos, saldos mensais, proventos e regras aprendidas.
        // Arquivo 1.0 continua sendo lido: as seções novas simplesmente não vêm.
        backup.put("versao", "2.0");
        backup.put("data", LocalDate.now().toString());
        Map<String, Object> usuarioMap = new LinkedHashMap<>();
        usuarioMap.put("reservaEmergencia", usuario.getReservaEmergencia());
        backup.put("usuario", usuarioMap);
        backup.put("categorias", categorias);
        backup.put("lancamentos", lancamentos);
        backup.put("orcamentos", orcamentos);
        backup.put("cartoes", cartoes);
        backup.put("faturas", faturas);
        backup.put("recorrencias", recorrencias);
        backup.put("investimentos", investimentos);
        backup.put("saldosMensais", saldosMensais);
        backup.put("proventos", proventos);
        backup.put("regrasCategorizacao", regras);
        return backup;
    }

    /**
     * O que aconteceria se este arquivo fosse importado. Não grava nada.
     *
     * <p>A importação soma ao que já existe na conta: sem conferir antes, um
     * arquivo importado duas vezes dobra os lançamentos em silêncio.
     *
     * <p>A lista de repetidos vem inteira, e não apenas contada, de propósito.
     * "Mesma descrição, valor, data, tipo e categoria" tanto pode ser a mesma
     * compra importada de novo quanto duas compras iguais no mesmo dia — quem
     * sabe disso é a pessoa, não o app.
     */
    @SuppressWarnings("unchecked")
    public PreviaImportacaoResponse previa(Map<String, Object> backup) {
        Usuario usuario = usuarioService.getAutenticado();

        var categorias  = (List<Map<String, Object>>) backup.getOrDefault("categorias", List.of());
        var lancamentos = (List<Map<String, Object>>) backup.getOrDefault("lancamentos", List.of());
        var orcamentos  = new ArrayList<>((List<Map<String, Object>>) backup.getOrDefault("orcamentos", List.of()));
        orcamentos.addAll((List<Map<String, Object>>) backup.getOrDefault("metas", List.of()));

        Map<Long, String> nomeNoArquivo = new HashMap<>();
        for (var c : categorias) nomeNoArquivo.put(toLong(c.get("id")), (String) c.get("nome"));

        // Tudo que já está na conta, carregado uma vez só — nada de consulta
        // dentro de laço.
        Set<String> nomesDaConta = new HashSet<>();
        for (var c : categoriaRepository.findAllByUsuario(usuario)) nomesDaConta.add(c.getNome());

        Set<String> orcamentosDaConta = new HashSet<>();
        for (var o : orcamentoRepository.findAllByUsuario(usuario)) {
            orcamentosDaConta.add(chaveOrcamento(o.getCategoria().getNome(), o.getMes(), o.getAno()));
        }

        Map<String, Integer> lancamentosDaConta = new HashMap<>();
        for (var l : lancamentoRepository.findAllByUsuario(usuario)) {
            lancamentosDaConta.merge(chaveLancamento(l.getDescricao(), l.getValor(), l.getData(),
                    l.getTipo().name(), l.getCategoria() == null ? "" : l.getCategoria().getNome()),
                    1, Integer::sum);
        }

        int categoriasNovas = 0;
        Set<String> nomesVistos = new HashSet<>();
        for (var c : categorias) {
            String nome = (String) c.get("nome");
            if (nomesVistos.add(nome) && !nomesDaConta.contains(nome)) categoriasNovas++;
        }

        // Conta por chave para respeitar repetição legítima: duas compras iguais
        // no mesmo dia são duas, e só a diferença entra.
        Map<String, Integer> contagemNoArquivo = new LinkedHashMap<>();
        Map<String, Map<String, Object>> primeiroDaChave = new LinkedHashMap<>();
        for (var l : lancamentos) {
            String chave = chaveLancamento((String) l.get("descricao"), toBD(l.get("valor")),
                    LocalDate.parse((String) l.get("data")), (String) l.get("tipo"),
                    nomeNoArquivo.getOrDefault(toLong(l.get("categoriaId")), ""));
            contagemNoArquivo.merge(chave, 1, Integer::sum);
            primeiroDaChave.putIfAbsent(chave, l);
        }

        List<PreviaImportacaoResponse.LancamentoRepetido> repetidos = new ArrayList<>();
        int lancamentosNovos = 0;
        for (var e : contagemNoArquivo.entrySet()) {
            int doArquivo = e.getValue();
            int daConta = lancamentosDaConta.getOrDefault(e.getKey(), 0);
            lancamentosNovos += Math.max(0, doArquivo - daConta);
            if (daConta > 0) {
                var l = primeiroDaChave.get(e.getKey());
                repetidos.add(new PreviaImportacaoResponse.LancamentoRepetido(
                        (String) l.get("descricao"), toBD(l.get("valor")),
                        LocalDate.parse((String) l.get("data")), (String) l.get("tipo"),
                        nomeNoArquivo.getOrDefault(toLong(l.get("categoriaId")), ""),
                        doArquivo, daConta));
            }
        }

        int orcamentosNovos = 0;
        Set<String> orcamentosVistos = new HashSet<>();
        for (var o : orcamentos) {
            String chave = chaveOrcamento(nomeNoArquivo.getOrDefault(toLong(o.get("categoriaId")), ""),
                    toInt(o.get("mes")), toInt(o.get("ano")));
            if (orcamentosVistos.add(chave) && !orcamentosDaConta.contains(chave)) orcamentosNovos++;
        }

        return new PreviaImportacaoResponse(
                String.valueOf(backup.getOrDefault("versao", "desconhecida")),
                categorias.size(), categoriasNovas,
                lancamentos.size(), lancamentosNovos,
                orcamentos.size(), orcamentosNovos,
                ((List<?>) backup.getOrDefault("cartoes", List.of())).size(),
                ((List<?>) backup.getOrDefault("recorrencias", List.of())).size(),
                repetidos);
    }

    /** Identidade de um lançamento, para comparar arquivo e conta. */
    private String chaveLancamento(String descricao, BigDecimal valor, LocalDate data,
                                   String tipo, String categoria) {
        return texto(descricao) + "|"
                + (valor == null ? "" : valor.stripTrailingZeros().toPlainString()) + "|"
                + data + "|" + tipo + "|" + texto(categoria);
    }

    private String chaveOrcamento(String categoria, Integer mes, Integer ano) {
        return texto(categoria) + "|" + mes + "|" + ano;
    }

    private String texto(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }

    /**
     * @param pularRepetidos quando verdadeiro, lançamento que já existe na conta
     *                       (mesma descrição, valor, data, tipo e categoria) não
     *                       é gravado de novo. A tela só oferece essa escolha
     *                       depois de mostrar a lista pela prévia.
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importar(Map<String, Object> backup, boolean pularRepetidos) {
        if (backup == null || backup.isEmpty()) {
            throw new IllegalArgumentException("Arquivo de backup vazio ou inválido");
        }
        if (!(backup.get("categorias") instanceof List) && !(backup.get("lancamentos") instanceof List)) {
            throw new IllegalArgumentException("Estrutura do backup inválida: campos 'categorias' e 'lancamentos' ausentes");
        }

        Usuario usuario = usuarioService.getAutenticado();

        Map<String, Object> usuarioData = (Map<String, Object>) backup.get("usuario");
        if (usuarioData != null && usuarioData.get("reservaEmergencia") != null) {
            usuario.setReservaEmergencia(toBD(usuarioData.get("reservaEmergencia")));
            usuarioRepository.save(usuario);
        }

        List<Map<String, Object>> categorias = (List<Map<String, Object>>) backup.getOrDefault("categorias", List.of());
        Map<Long, Long> catIdMap = new HashMap<>();

        // Pass 1: root categories
        for (Map<String, Object> c : categorias) {
            if (c.get("categoriaPaiId") == null) {
                Categoria cat = categoriaRepository.save(Categoria.builder()
                        .nome((String) c.get("nome"))
                        .tipo(TipoTransacao.valueOf((String) c.get("tipo")))
                        .cor((String) c.get("cor"))
                        .usuario(usuario)
                        .build());
                catIdMap.put(toLong(c.get("id")), cat.getId());
            }
        }
        // Pass 2: subcategories
        for (Map<String, Object> c : categorias) {
            if (c.get("categoriaPaiId") != null) {
                Long newPaiId = catIdMap.get(toLong(c.get("categoriaPaiId")));
                Categoria pai = newPaiId != null ? categoriaRepository.findById(newPaiId).orElse(null) : null;
                Categoria cat = categoriaRepository.save(Categoria.builder()
                        .nome((String) c.get("nome"))
                        .tipo(TipoTransacao.valueOf((String) c.get("tipo")))
                        .cor((String) c.get("cor"))
                        .categoriaPai(pai)
                        .usuario(usuario)
                        .build());
                catIdMap.put(toLong(c.get("id")), cat.getId());
            }
        }

        // O que não puder ser gravado é contado e explicado no fim, em vez de
        // sumir num "continue" silencioso.
        List<String> avisos = new ArrayList<>();

        List<Map<String, Object>> lancamentos = (List<Map<String, Object>>) backup.getOrDefault("lancamentos", List.of());
        int lancCount = 0;
        int lancPulados = 0;
        int lancSemCategoria = 0;

        // Quantas vezes cada lançamento já existe na conta. Contar, e não apenas
        // marcar como existente, preserva repetição legítima: se a conta tem uma
        // e o arquivo traz duas, entra uma.
        Map<String, Integer> saldoRepetidos = new HashMap<>();
        if (pularRepetidos) {
            for (Lancamento existente : lancamentoRepository.findAllByUsuario(usuario)) {
                saldoRepetidos.merge(chaveLancamento(existente.getDescricao(), existente.getValor(),
                        existente.getData(), existente.getTipo().name(),
                        existente.getCategoria() == null ? "" : existente.getCategoria().getNome()),
                        1, Integer::sum);
            }
        }

        for (Map<String, Object> l : lancamentos) {
            Long catId = catIdMap.get(toLong(l.get("categoriaId")));
            Optional<Categoria> cat = catId == null ? Optional.empty() : categoriaRepository.findById(catId);
            if (cat.isEmpty()) {
                lancSemCategoria++;
                continue;
            }

            if (pularRepetidos) {
                String chave = chaveLancamento((String) l.get("descricao"), toBD(l.get("valor")),
                        LocalDate.parse((String) l.get("data")), (String) l.get("tipo"),
                        cat.get().getNome());
                int restante = saldoRepetidos.getOrDefault(chave, 0);
                if (restante > 0) {
                    saldoRepetidos.put(chave, restante - 1);
                    lancPulados++;
                    continue;
                }
            }

            lancamentoRepository.save(Lancamento.builder()
                    .descricao((String) l.get("descricao"))
                    .valor(toBD(l.get("valor")))
                    .data(LocalDate.parse((String) l.get("data")))
                    .tipo(TipoTransacao.valueOf((String) l.get("tipo")))
                    .categoria(cat.get())
                    .usuario(usuario)
                    .build());
            lancCount++;
        }

        // Backup gerado antes de Metas virar Orçamentos ainda traz a seção
        // "metas". São a mesma coisa — limite por categoria e mês — então o
        // arquivo antigo continua sendo lido, com as metas entrando como
        // orçamento. Orçamento que já exista para a mesma categoria e mês
        // vence: o arquivo não sobrescreve o que está no banco.
        List<Map<String, Object>> metasAntigas =
                (List<Map<String, Object>>) backup.getOrDefault("metas", List.of());

        List<Map<String, Object>> orcamentos = new ArrayList<>(
                (List<Map<String, Object>>) backup.getOrDefault("orcamentos", List.of()));
        orcamentos.addAll(metasAntigas);
        int orcCount = 0;
        // Só um orçamento por categoria e mês: é restrição do banco, e o arquivo
        // pode trazer a mesma competência duas vezes, uma como orçamento e outra
        // como meta antiga. Sem esta checagem a importação inteira falharia.
        Set<String> jaGravados = new HashSet<>();
        for (Map<String, Object> orc : orcamentos) {
            Long catId = catIdMap.get(toLong(orc.get("categoriaId")));
            if (catId == null) continue;
            Optional<Categoria> cat = categoriaRepository.findById(catId);
            if (cat.isEmpty()) continue;

            Integer mes = toInt(orc.get("mes"));
            Integer ano = toInt(orc.get("ano"));
            if (!jaGravados.add(catId + "|" + mes + "|" + ano)) continue;
            if (orcamentoRepository.existsByUsuarioAndCategoriaAndMesAndAno(usuario, cat.get(), mes, ano)) continue;

            orcamentoRepository.save(OrcamentoMensal.builder()
                    .mes(mes)
                    .ano(ano)
                    .valorLimite(toBD(orc.get("valorLimite")))
                    .categoria(cat.get())
                    .usuario(usuario)
                    .build());
            orcCount++;
        }

        // --- seções que só existem a partir da versão 2.0 ---

        List<Map<String, Object>> investimentos =
                (List<Map<String, Object>>) backup.getOrDefault("investimentos", List.of());
        Map<Long, Investimento> invPorIdDoArquivo = new HashMap<>();
        for (Map<String, Object> i : investimentos) {
            Investimento salvo = investimentoRepository.save(Investimento.builder()
                    .nome((String) i.get("nome"))
                    .tipo(TipoInvestimento.valueOf((String) i.get("tipo")))
                    .instituicao((String) i.get("instituicao"))
                    .ticker((String) i.get("ticker"))
                    .cotas(i.get("cotas") == null ? null : toBD(i.get("cotas")))
                    .precoUnitario(i.get("precoUnitario") == null ? null : toBD(i.get("precoUnitario")))
                    .usuario(usuario)
                    .build());
            invPorIdDoArquivo.put(toLong(i.get("id")), salvo);
        }

        int saldoCount = 0, saldoDescartado = 0;
        for (Map<String, Object> sn : (List<Map<String, Object>>) backup.getOrDefault("saldosMensais", List.of())) {
            Investimento inv = invPorIdDoArquivo.get(toLong(sn.get("investimentoId")));
            if (inv == null) { saldoDescartado++; continue; }
            snapshotRepository.save(SnapshotMensal.builder()
                    .investimento(inv).mes(toInt(sn.get("mes"))).ano(toInt(sn.get("ano")))
                    .valor(toBD(sn.get("valor"))).usuario(usuario).build());
            saldoCount++;
        }

        int proventoCount = 0, proventoDescartado = 0;
        for (Map<String, Object> pr : (List<Map<String, Object>>) backup.getOrDefault("proventos", List.of())) {
            Investimento inv = invPorIdDoArquivo.get(toLong(pr.get("investimentoId")));
            if (inv == null) { proventoDescartado++; continue; }
            proventoRepository.save(Provento.builder()
                    .investimento(inv).mes(toInt(pr.get("mes"))).ano(toInt(pr.get("ano")))
                    .valor(toBD(pr.get("valor"))).usuario(usuario).build());
            proventoCount++;
        }

        int regraCount = 0, regraDescartada = 0;
        Set<String> chavesGravadas = new HashSet<>();
        for (Map<String, Object> rg : (List<Map<String, Object>>) backup.getOrDefault("regrasCategorizacao", List.of())) {
            Long catId = catIdMap.get(toLong(rg.get("categoriaId")));
            Optional<Categoria> cat = catId == null ? Optional.empty() : categoriaRepository.findById(catId);
            String chave = (String) rg.get("chave");
            if (cat.isEmpty() || chave == null || chave.isBlank()) { regraDescartada++; continue; }
            // Uma regra por chave: a tabela espera isso e o código procura por ela.
            if (!chavesGravadas.add(chave)) continue;
            if (regraRepository.findByChaveAndUsuario(chave, usuario).isPresent()) continue;
            regraRepository.save(RegraCategorizacao.builder()
                    .chave(chave).categoria(cat.get()).usuario(usuario).build());
            regraCount++;
        }

        if (lancSemCategoria > 0)
            avisos.add(lancSemCategoria + " lançamento(s) ficaram de fora: a categoria deles não veio no arquivo");
        if (saldoDescartado > 0)
            avisos.add(saldoDescartado + " saldo(s) mensal(is) ficaram de fora: o investimento deles não veio no arquivo");
        if (proventoDescartado > 0)
            avisos.add(proventoDescartado + " provento(s) ficaram de fora: o investimento deles não veio no arquivo");
        if (regraDescartada > 0)
            avisos.add(regraDescartada + " regra(s) aprendida(s) ficaram de fora: a categoria delas não veio no arquivo");

        List<Map<String, Object>> cartoes = (List<Map<String, Object>>) backup.getOrDefault("cartoes", List.of());
        Map<Long, Long> cartIdMap = new HashMap<>();
        for (Map<String, Object> c : cartoes) {
            CartaoCredito saved = cartaoRepository.save(CartaoCredito.builder()
                    .nome((String) c.get("nome"))
                    .limite(toBD(c.get("limite")))
                    .diaVencimento(toInt(c.get("diaVencimento")))
                    .cor((String) c.getOrDefault("cor", "#6366f1"))
                    .usuario(usuario)
                    .build());
            Long oldId = toLong(c.get("id"));
            if (oldId != null) cartIdMap.put(oldId, saved.getId());
        }

        List<Map<String, Object>> faturas = (List<Map<String, Object>>) backup.getOrDefault("faturas", List.of());
        int faturaCount = 0;
        for (Map<String, Object> f : faturas) {
            Long newCartaoId = cartIdMap.get(toLong(f.get("cartaoId")));
            if (newCartaoId == null) continue;
            Optional<CartaoCredito> cartao = cartaoRepository.findById(newCartaoId);
            if (cartao.isEmpty()) continue;
            faturaRepo.save(FaturaMensalCartao.builder()
                    .cartao(cartao.get())
                    .mes(toInt(f.get("mes")))
                    .ano(toInt(f.get("ano")))
                    .valor(toBD(f.get("valor")))
                    .usuario(usuario)
                    .build());
            faturaCount++;
        }

        List<Map<String, Object>> recorrencias = (List<Map<String, Object>>) backup.getOrDefault("recorrencias", List.of());
        int recCount = 0;
        for (Map<String, Object> r : recorrencias) {
            Long catId = catIdMap.get(toLong(r.get("categoriaId")));
            if (catId == null) continue;
            Optional<Categoria> cat = categoriaRepository.findById(catId);
            if (cat.isEmpty()) continue;
            recorrenciaRepository.save(Recorrencia.builder()
                    .descricao((String) r.get("descricao"))
                    .valor(toBD(r.get("valor")))
                    .tipo(TipoTransacao.valueOf((String) r.get("tipo")))
                    .frequencia(FrequenciaRecorrencia.valueOf((String) r.get("frequencia")))
                    .diaReferencia(toInt(r.get("diaReferencia")))
                    .dataInicio(LocalDate.parse((String) r.get("dataInicio")))
                    .dataFim(r.get("dataFim") != null ? LocalDate.parse((String) r.get("dataFim")) : null)
                    .ativa(Boolean.TRUE.equals(r.get("ativa")))
                    .categoria(cat.get())
                    .usuario(usuario)
                    .build());
            recCount++;
        }

        Map<String, Object> resumo = new LinkedHashMap<>();
        resumo.put("investimentos", investimentos.size());
        resumo.put("saldosMensais", saldoCount);
        resumo.put("proventos", proventoCount);
        resumo.put("regrasCategorizacao", regraCount);
        resumo.put("avisos", avisos);
        resumo.putAll(Map.of(
                "categorias", catIdMap.size(),
                "lancamentos", lancCount,
                "lancamentosPulados", lancPulados,
                "orcamentos", orcCount,
                "cartoes", cartoes.size(),
                "faturas", faturaCount,
                "recorrencias", recCount
        ));
        return resumo;
    }

    private BigDecimal toBD(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal) return (BigDecimal) val;
        return new BigDecimal(val.toString());
    }

    private Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Long) return (Long) val;
        return ((Number) val).longValue();
    }

    private Integer toInt(Object val) {
        if (val == null) return null;
        if (val instanceof Integer) return (Integer) val;
        return ((Number) val).intValue();
    }
}
