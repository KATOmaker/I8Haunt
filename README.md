# I8Haunt

Plugin Paper **26.3 (Minecraft 26.3)** de manifestações visuais do **I8**: uma silhueta com a skin do I8 aparece **de longe**, observa o jogador e **some imediatamente assim que alguém olha para ela**, com som e partículas vermelhas de sangue.

- **0% de atuação no mundo:** nada é colocado, removido, quebrado, coletado ou dropado.
- **0% de interação com jogadores:** entidade `Mannequin` sem IA, imóvel, invulnerável, não persistente, com dano e interações cancelados.
- **Alvo sempre aleatório** entre jogadores online (nunca focado em um só).
- **100% das vezes a ≥ 48 blocos de qualquer jogador** (configurável).
- **Atmosfera preferida:** chuva, noite ou caverna; intervalos sorteados entre ~35 min, 1h, 2h e 3h.
- **10 formas** de manifestação, liberadas conforme o nível de XP (1–10: 2 formas · 11–20: 4 · 21–30: 6 · 31–40: 8 · 41+: 10).
- Nick da entidade: **`I8`**, com a skin enviada (idêntica à skin do perfil Mojang `i8`, embutida no config).

## Comandos (permissão `i8haunt.admin`, padrão OP)

| Comando | Descrição |
|---|---|
| `/i8haunt test [jogador]` | Dispara uma manifestação imediata para teste |
| `/i8haunt status` | Status, próxima aparição e total de manifestações |
| `/i8haunt reload` | Recarrega `config.yml` |

## Instalação

1. Baixe `I8Haunt-1.0.0.jar` (em `build/` ou na Release `v1.0.0`).
2. Coloque em `plugins/` de um servidor **Paper 26.3+**.
3. Reinicie o servidor; `plugins/I8Haunt/config.yml` será gerado automaticamente.
4. Ajuste o `config.yml` e rode `/i8haunt reload`.

## Compilar

Requer Java 21+ e as bibliotecas de um servidor Paper 26.3 em `E:\LLSMP\LagLegal\server` (ajuste `$server` em `build.ps1` para o seu caminho):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

O jar é gerado em `build/I8Haunt-1.0.0.jar`.

## Documentação

Veja [`RELATORIO.md`](RELATORIO.md) para o detalhamento completo de todas as formas, regras, parâmetros do `config.yml` e validações.
