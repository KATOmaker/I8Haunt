# I8BossFight v1.1.0 — Boss Fight Oficial do **I8** (Pós-Ender Dragon)

> **⚠️ NÃO instalado no servidor ainda.** Este módulo está pronto no GitHub para revisão, testes futuros e inclusão dos áudios de dublagem.

## Como chegar na dimensão `i8_void` (Ritual Pós-Ender Dragon)
1. **Crafte o `Selo do I8` (*Coração do Silêncio*)** na Crafting Table:
   ```
   [ Echo Shard    ] [ Elytra          ] [ Echo Shard    ]
   [ Dragon Breath ] [ Nether Star     ] [ Dragon Breath ]
   [ Shulker Shell ] [ Netherite Ingot ] [ Shulker Shell ]
   ```
2. **Monte o Altar do Vazio** em qualquer lugar:
   - **`CRYING_OBSIDIAN`** no chão
   - **`DRAGON_EGG`** (Ovo do Dragão) em cima dela *(por padrão **NÃO é consumido** — `portal.consume-dragon-egg: false`!)*
   - **4 `END_ROD`** ou **4 `SOUL_LANTERN`** nos 4 lados (N/S/L/O), a **2 blocos** de distância
3. **Clique com o botão direito no Ovo do Dragão** segurando o **`Selo do I8`** → raios, som de abertura do portal, fala dublada `portal_open.ogg` e uma **Fenda do Vazio** fica aberta por **60s**, puxando quem encostar para a dimensão `i8_void`!

## Baseado no `LagLegalMastery` (Mais forte que o Ender Dragon buffado!)
Calibrado **acima do Ender Dragon buffado** (`VanillaBosses`: 200 HP base → ~400 solo / ~1.000 em 4 jogadores no nível 50) e **acima de O Abismo** (`870 HP / 24 dmg`):
- **HP base**: `2600` (`+55%` por jogador extra, `+2,5%` por nível médio acima de 20 → solo nv. 50 = **4.550 HP**, 4 players nv. 50 = **12.057 HP**)
- **Armadura / Tenacidade**: `14` / `8` (aguenta combos de `Sharpness 10` e `Breach 6`)
- **Dano por fase**: `20` (F1) → `28` (F2) → `36` (F3) (`+1,5%` por nível acima de 20)
- **Fases em 66% e 33% HP** + **Fúria** em `15%`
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
- Pasta configurada das gravações: `C:\Users\Kayky\Desktop\Dublagens do I8`
- Consulte [`ROTEIRO_DUBLAGEM.md`](./ROTEIRO_DUBLAGEM.md) para as **25 falas**, emoções e receita de efeitos de várias almas falando juntas.
- Template pronto em [`resource-pack-template/`](./resource-pack-template/) com `pack.mcmeta` e `assets/i8boss/sounds.json`.

## Regras da Batalha Final
- **Todos os jogadores são puxados**: quando o I8 for invocado (pela Fenda do Vazio ou comando), `entry.pull-all-players: true` teleporta **todos os jogadores online** para `i8_void` e inicia a contagem.
- **Modo espectador + prisão na dimensão**: quem morrer durante a luta renasce dentro de `i8_void` em **`SPECTATOR`**, impedido de sair da dimensão (e `/i8boss leave` fica bloqueado) até o fim da batalha.
- **Dois finais possíveis**:
  - **Vitória**: todos os espectadores voltam para `SURVIVAL`, recebem XP/loot e retornam ao `hub` após `45s`.
  - **Derrota (*Final Ruim*)**: se **todos** morrerem, toca `defeat.ogg`, exibe o título **`FINAL RUIM`** por `8s`, restaura o modo de jogo e devolve todos ao `hub`.

## Comandos
- `/i8boss info` | `/i8boss solo` | `/i8boss group` | `/i8boss join` | `/i8boss start` | `/i8boss leave` | `/i8boss status`
- Admin: `/i8boss seal [jogador]` | `/i8boss portal` | `/i8boss arena` | `/i8boss phase <2|3>` | `/i8boss stop` | `/i8boss reload`

## Compilar
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```
Gera `build\I8BossFight-1.0.0.jar` (Paper 26.3 / Java 21+).
