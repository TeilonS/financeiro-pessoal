# Decisões e Bugs — Controle Financeiro Pessoal

> **Correção de 28/12/2026.** Este documento descrevia uma categorização por
> IA (Claude API) que **nunca existiu no código**. A categorização real é por
> palavras-chave e por regras que o app aprende quando o usuário classifica uma
> transação — em `service/parser/CategorizadorAutomatico.java`. Não há pasta
> `ia/`, nem `ANTHROPIC_API_KEY`, nem pontuação de confiança. Os trechos abaixo
> foram ajustados; o que falar de IA é plano antigo, não o que está no ar.

## Decisões técnicas
| Data | Decisão | Motivo |
|------|---------|--------|
| 2026 | H2 para dev, PostgreSQL para prod | Agilidade local sem instalar banco |
| 2026 | JWT stateless | Sem sessão no servidor |
| 2026 | Isolamento por usuário no nível do repository | Segurança — nunca expor dados de outro usuário |
| 2026 | Categorização por palavras-chave e regras aprendidas | Sem dependência externa, sem custo por chamada e sem mandar extrato para fora |
| 2026 | Sem regra que case → TransacaoPendente | Usuário revisa só o que o app não soube classificar |
| 2026 | SnapshotMensal manual | Mais simples e confiável que integração com corretoras |
| 2026 | OFX + CSV como formatos de extrato | Suportados pela maioria dos bancos BR |

## Regras de negócio importantes
- Usuário só vê seus próprios Lancamentos, Metas, Investimentos
- Lancamento.tipo deve bater com Categoria.tipo
- Meta é por categoria + mês/ano — não pode duplicar
- SnapshotMensal é único por investimento + mês/ano
- TransacaoPendente some após confirmação → vira Lancamento real
- Sem pontuação de confiança: ou uma regra casa (e do mesmo tipo, receita ou despesa), ou vai para revisão

## Bugs resolvidos
| Data | Bug | Causa | Solução |
|------|-----|-------|---------|
| — | — | — | — |
