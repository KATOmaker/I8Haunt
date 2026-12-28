# I8BossFight v1.0.0 — Boss Fight Oficial do **I8**

> **⚠️ NÃO instalado no servidor ainda.** Este módulo está pronto no GitHub para revisão, testes futuros e inclusão dos áudios de dublagem.

## Baseado no `LagLegalMastery`
Calibrado diretamente acima do boss final atual do servidor (**O Abismo**, `870 HP / 24 dmg`), mantendo a mesma lógica de sala, progressão e escalonamento:
- **HP base**: `1800` (`+50%` por jogador extra, `+2%` por nível médio acima de 20)
- **Dano por fase**: `16` (F1) → `22` (F2) → `28` (F3) (`+1%` por nível acima de 20)
- **Fases em 66% e 33% HP** (mesmo padrão de `VanillaBosses`) + **Fúria** em `15%`
- **Contagem regressiva**: `15s` solo / `5s` grupo
- **Timer de loot** (`45s`) e retorno automático para `hub`

## Dimensão Exclusiva (`i8_void`)
- Gerada automaticamente por `VoidDimension.java` (vazio eterno, `ChunkGenerator` vazio).
- Arena circular monumental de ardósia profunda e obsidiana chorona, 8 pilares com fogo de almas, borda de barreiras invisíveis e **4 altares elementais** (Leste = Elétrico, Norte = Fogo, Oeste = Terra, Sul = Ar).

## As 3 Fases
1. **Fase 1 — O Despertar das Almas (100%–66%)**: teleporte, rotação entre os 4 elementos (raios marcados, anel de fogo, pilares de terra, rajada/puxão de ar) e **Raid 1** (aos 80% HP).
2. **Fase 2 — Tempestade do Vazio (66%–33%)**: trovoada eterna, escudo invulnerável protegido por **4 Cristais das Almas** nos altares, **Raid 2** de Blazes, meteoros e impacto sísmico.
3. **Fase 3 — Coro das Mil Almas (33%–0%)**: escuridão, **3 clones ilusórios** do I8 (bater no falso causa dano e risada!), **combos duplos** (**Vórtice Elétrico** = Ar+Elétrico, **Erupção Sísmica** = Fogo+Terra), teleporte relâmpago com ataque, **Fúria** aos 15% e **Último Suspiro** ao morrer!

## Dublagem & Resource Pack
- Consulte [`ROTEIRO_DUBLAGEM.md`](./ROTEIRO_DUBLAGEM.md) para as **24 falas**, emoções e receita de efeitos de várias almas falando juntas.
- Template pronto em [`resource-pack-template/`](./resource-pack-template/) com `pack.mcmeta` e `assets/i8boss/sounds.json`.

## Comandos
- `/i8boss solo` / `/i8boss group` / `/i8boss join` / `/i8boss start` / `/i8boss leave` / `/i8boss status`
- Admin: `/i8boss arena` | `/i8boss phase <2|3>` | `/i8boss stop` | `/i8boss reload`

## Compilar
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```
Gera `build\I8BossFight-1.0.0.jar` (Paper 26.3 / Java 21+).
