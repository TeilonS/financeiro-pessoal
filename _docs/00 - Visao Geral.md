# Controle Financeiro Pessoal — Visão Geral

> **Correção de 28/12/2026.** Este documento descrevia uma categorização por
> IA (Claude API) que **nunca existiu no código**. A categorização real é por
> palavras-chave e por regras que o app aprende quando o usuário classifica uma
> transação — em `service/parser/CategorizadorAutomatico.java`. Não há pasta
> `ia/`, nem `ANTHROPIC_API_KEY`, nem pontuação de confiança. Os trechos abaixo
> foram ajustados; o que falar de IA é plano antigo, não o que está no ar.

## O que é
API REST em Java/Spring Boot para controle de receitas e despesas pessoais.
Categorias, saldo mensal, relatório por período, importação de extrato bancário e controle de investimentos.

## Dois objetivos
- **Uso real pessoal** — Teilon usa no dia a dia para controlar finanças
- **Portfólio** — demonstra Spring Boot 3, JWT, JPA e leitura de extratos bancários (OFX e CSV de 6 bancos)

## Diferenciais
- Importação de extrato OFX e CSV (Nubank, Itaú, Inter, C6)
- Categorização automática por palavras-chave e regras aprendidas — o que não casar com segurança fica pendente de revisão
- Alertas de meta estourada por categoria
- Controle de investimentos com histórico mensal de evolução
- Isolamento total por usuário — cada um vê só seus dados

## Status
- Criado em: 2026
- Desenvolvedor: Teilon Santos
- Finalidade: Uso pessoal + Portfólio Java

## Repositório
- GitHub: github.com/TeilonS (criar repo: financeiro-pessoal)
