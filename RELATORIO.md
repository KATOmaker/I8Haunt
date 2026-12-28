# RELATÓRIO COMPLETO — Plugin `I8Haunt` v1.0.0

> **STATUS: NÃO INSTALADO NO SERVIDOR.** Nada foi copiado para `E:\LLSMP\LagLegal\server\plugins`, nenhum arquivo do servidor em produção foi alterado e o servidor não foi reiniciado por causa deste plugin. Aguardando sua análise e confirmação.

---

## 1. O que foi criado

Tudo está em `C:\Users\Kayky\Documents\Projeto Padrão\I8Haunt\`:

| Arquivo | Finalidade |
|---|---|
| `build\I8Haunt-1.0.0.jar` | **Plugin pronto** (jar compilado e testado) |
| `src\main\java\laglegal\haunt\I8Haunt.java` | Classe principal: agenda, sorteio de alvo, atmosfera, posicionamento, detecção de visão, comandos e listeners de proteção |
| `src\main\java\laglegal\haunt\HauntConfig.java` | Leitura tipada e validada do `config.yml` |
| `src\main\java\laglegal\haunt\HauntForm.java` | As **10 formas** de manifestação, liberação por nível e padrões de partículas |
| `src\main\java\laglegal\haunt\I8Entity.java` | Criação do `Mannequin` com a skin do I8 e flags de "zero interação" |
| `src\main\java\laglegal\haunt\HauntSession.java` | Ciclo de vida de uma manifestação: animação de partículas, som e desaparecimento |
| `src\main\resources\plugin.yml` | Metadados, `api-version: '26.3'`, comando e permissão |
| `src\main\resources\config.yml` | **Todas** as opções editáveis (comentadas em português) |
| `src\main\resources\i8-skin.png` | Cópia exata da imagem da skin que você enviou (64×64) |
| `build.ps1` | Script para recompilar o jar (usado no develop; Java 25 + bibliotecas do próprio servidor) |
| `dev-libs\annotations-26.0.2.jar` | Dependência apenas para compilação (não vai no jar) |

---

## 2. A skin e o nick "I8"

- Comparei a imagem enviada (`image.png`, 64×64) com a skin do perfil Mojang **`i8`** (`742408728da244fb9d5acae51ab2dc39`): são **idênticas** exceto por 2 pixels de canal alpha em `(63, 31)` (transparentes na Mojang, quase transparentes no arquivo enviado).
- Por isso o plugin embute no `config.yml` a propriedade `textures` (base64) oficial daquele perfil — **a skin carrega sem depender de lookup online**, sem precisar de site externo de skins, e é exatamente a skin que você mandou.
- A entidade usa `org.bukkit.entity.Mannequin` (recurso nativo do Paper 26.3 / MC 26.3). Foi aplicado:
  - `ResolvableProfile` com nome **`I8`**, UUID do perfil e a propriedade `textures` da skin;
  - `customName = "I8"`, `description = "I8"`, `show-name: true` configurável (se quiser sem o nome flutuando, mude para `false`);
  - capa desativada (`cape: false`), jaqueta e chapéu ativados.

### Por que `Mannequin` e não um player fake/npc?
Porque `Mannequin` é uma **entidade de decoração do próprio Minecraft**: não tem IA, não anda, não ataca, não pega itens, não quebra/coloca blocos, não sofre dano, não tem gravidade, não é persistente (não fica salvo no mundo) e não dropa nada. Além disso registrei listeners que cancelam `EntityDamageEvent`, `PlayerInteractEntityEvent` e `EntityInteractEvent` envolvendo qualquer entidade do plugin. Resultado: **0% de atuação no mundo e 0% de interação com jogadores**. Som e partículas são exclusivamente efeitos visuais/sonoros client-side (não alteram blocos nem entidades).

---

## 3. Regras de agendamento e sorteio do alvo

- **Nunca foca em um jogador fixo**: a cada manifestação é sorteado um jogador aleatório entre os online, no mundo `world` (configurável em `allowed-worlds`), vivo e não em modo espectador. Existe uma memória dos últimos `3` alvos (`recent-target-memory`) para evitar repetir o mesmo jogador em sequência quando há outros online. (Se só houver 1 jogador online, obviamente ele é o único elegível.)
- **Intervalo eventual e variado** (sorteado com pesos a cada ciclo, com ±4 min de jitter):

| Faixa | Minutos | Peso | Chance aprox. |
|---|---|---|---|
| Curta | 30–40 min (base 35) | 35 | 35% |
| 1 hora | ~60 min | 25 | 25% |
| 2 horas | ~120 min | 20 | 20% |
| 3 horas | ~180 min | 20 | 20% |

- Se chegar a hora e **não** houver clima/noite/caverna, a tentativa é adiada em `10 min` (`retry-minutes`), salvo nos `20%` de chance de aparecer mesmo fora da atmosfera (`chance-outside-atmosphere: 0.20`) — para "costuma aparecer" não virar "só aparece" nem "aparece sempre".
- **Atmosfera preferencial** (qualquer uma já libera):
  - chuva (`world.hasStorm()`);
  - noite (`time` entre `12500` e `23500`);
  - caverna (`lightFromSky <= 4` e pelo menos 6 blocos de teto acima do jogador).
- **Duração máxima sem ninguém olhar:** `75 s` (`max-lifetime-seconds`), para não deixar entidades paradas forever.

---

## 4. Distância e desaparecimento imediato ao ser visto

Estas são as garantias mais rigorosas do plugin:

1. **100% das vezes longe de qualquer player**: antes de spawnar, cada posição candidata é validada contra **todos os jogadores online no mesmo mundo** — distância 3D mínima de **48 blocos** (`min-distance-from-any-player`) tanto dos pés quanto da altura dos olhos do mannequin. Se qualquer jogador estiver mais perto, a posição é descartada (até 60 tentativas por manifestação; se nenhuma servir, a manifestação é adiada em vez de forçar).
2. **Aparece "de longe", mas visível**: o centro é sorteado entre **48 e 96 blocos** do alvo (`max-distance-from-target`), em terreno sólido com 2 blocos de ar livres, dentro de chunk carregado e com **linha de visão livre** do alvo até a entidade (`require-line-of-sight: true`).
3. **Some assim que o player ver**: a cada **2 ticks (0,1 s)** o plugin verifica, para **qualquer jogador online** (não só o alvo), se:
   - existe linha de visão livre até os olhos de algum I8 da manifestação, **e**
   - o jogador está olhando na direção dele dentro de um cone de **30°** (`sight-cone-degrees`).
   Se sim, **todas** as entidades da manifestação são removidas imediatamente, com som de sumida e um pequeno estouro de partículas vermelhas. Não existe "delay", não precisa chegar perto, não precisa clicar.
4. **Sempre de costas/virado para o alvo**: todas as entidades são orientadas na direção do jogador sorteado, reforçando a sensação de "está te observando".

---

## 5. Partículas vermelhas ("sangue") e efeito sonoro

- **Partículas**: `Particle.DUST` na cor vermelho-sangue `RGB(145, 0, 0)` (`particles.color-rgb`, `density`), com padrões diferentes por forma: pingando para baixo, coluna subindo, névoa lenta, chuva de sangue, órbita, rajadas de glitch, sangue pesado + `SOUL_FIRE_FLAME`. Forma 1 (`SOLITARY`) **não tem nenhum efeito**, como você pediu.
- **Sons (client-side, só para o jogador alvo / quem avistou)**:
  - surgimento: `AMBIENT_CAVE`, volume `0.35`, pitch `0.80` (sutil);
  - desaparecimento ao ser visto: `ENTITY_ENDERMAN_TELEPORT`, volume `0.55`, pitch `0.70`;
  - formas bizarras de nível alto: `ENTITY_WARDEN_HEARTBEAT`, volume `0.30`, e `AMBIENT_CAVE` intermitente.
  - Tudo pode ser desligado em `sound.enabled: false` / `particles.enabled: false`.

---

## 6. As 10 formas e a liberação por nível

Quantidade liberada = `min(10, max(2, 2 × ceil(nível / 10)))`:

| Nível do alvo | Formas liberadas |
|---|---|
| 1–10 | **2** |
| 11–20 | **4** |
| 21–30 | **6** |
| 31–40 | **8** |
| 41+ | **10** |

Todas são sorteadas **entre as liberadas** (sempre incluindo as anteriores), e quanto maior o nível, maior a chance de cair numa das bizarras:

| # | Nome interno | O que aparece | Partículas | Som |
|---|---|---|---|---|
| 1 | `solitario` | **1 I8 parado, sem efeito algum** (Herobrine clássico) | nenhum | nenhum |
| 2 | `cinco_em_fila` | **5 I8 lado a lado, um ao lado do outro** | sangue pingando | — |
| 3 | `observador` | 1 I8 imóvel encarando de longe | pingos lentos | `AMBIENT_CAVE` |
| 4 | `ge_meos` | 2 I8 assimétricos (um de pé, um agachado) | sangue | — |
| 5 | `pilar_de_sangue` | 1 I8 dentro de coluna vertical vermelha | coluna subindo | `ENTITY_WARDEN_HEARTBEAT` (`heavy-sound`, configurável) |
| 6 | `triangulo_silencioso` | 3 I8 em triângulo | névoa densa | **nenhum** |
| 7 | `cruz_flutuante` | 4 I8 em cruz + 1 flutuando acima | chuva de sangue | `AMBIENT_CAVE` |
| 8 | `pisca_pisca` | 1 I8 piscando (invisível/visível a cada ~0,5 s) | rajadas + chama de alma | `AMBIENT_CAVE` |
| 9 | `circulo_de_sangue` | 6 I8 em círculo ao redor de um centro vazio | poeira orbitando | heartbeat |
| 10 | `procissao` | 8 I8 em duas fileiras viradas para o alvo | sangue denso + chama de alma | `AMBIENT_CAVE` + heartbeat |

> Observação: na forma #5 o som pesado usa o `heavy-sound` do `config.yml` (padrão `ENTITY_WARDEN_HEARTBEAT`); se quiser `ENTITY_ENDERMAN_STARE` nela, é só trocar essa linha no config.

---

## 7. Comandos de teste (para você validar antes de liberar no servidor)

Permissão: `i8haunt.admin` (padrão: operadores).

| Comando | O que faz |
|---|---|
| `/i8haunt test` | Dispara **uma manifestação imediata** num jogador aleatório online (ignora só a condição de clima/noite/caverna; **mantém** todas as regras de distância mínima, linha de visão e sumir ao ser visto) |
| `/i8haunt test KATOnew` | Same, forçando o alvo `KATOnew` |
| `/i8haunt status` | Mostra se há manifestação ativa, tempo até a próxima, total de aparições e último alvo |
| `/i8haunt reload` | Recarrega `config.yml` e reagenda |

Isso permite testar na prática (com um jogador online) sem esperar 30–180 minutos.

---

## 8. Configuração completa (`config.yml`)

O arquivo gerado dentro do jar já contém todos os valores acima com comentários. Principais chaves editáveis:

- `entity.name`, `entity.show-name`, `entity.skin-textures-value`, `entity.cape/jacket/hats`
- `timing.intervals` (lista de `{minutes, weight}`), `jitter-minutes`, `retry-minutes`, `max-lifetime-seconds`, `check-sight-ticks`, `recent-target-memory`
- `placement.allowed-worlds`, `min-distance-from-any-player`, `max-distance-from-target`, `require-line-of-sight`, `sight-cone-degrees`, `max-position-attempts`
- `atmosphere.night-start`, `night-end`, `chance-outside-atmosphere`
- `particles.enabled`, `color-rgb`, `density`
- `sound.enabled`, `spawn-sound`, `spawn-volume`, `spawn-pitch`, `vanish-sound`, `vanish-volume`, `vanish-pitch`, `heavy-sound`, `heavy-volume`
- `general.debug` (logs de cada decisão no console)

---

## 9. Validação já feita (sem tocar no servidor de produção)

1. **Compilação**: `build.ps1` compilou as 5 classes Java contra a Paper API `26.3.build.278-stable` (Java 25) e gerou `I8Haunt-1.0.0.jar` com `plugin.yml`, `config.yml` e `i8-skin.png`.
2. **Teste de boot isolado**: subi uma instância separada de Paper 26.3 em pasta temporária (`%TEMP%\opencode\i8haunt-test`, porta `25599`, online-mode=false), **sem nenhum plugin do servidor real**:
   - `I8Haunt (1.0.0)` carregou e ativou sem erros: `[I8Haunt] I8Haunt ativado (proxima manifestacao em 122m59s).`
   - Nesse teste encontrei e corrigi um bug real: o UUID do perfil Mojang vem sem hífens (`742408728da244fb9d5acae51ab2dc39`), o que fazia `UUID.fromString` falhar no `onEnable`. Corrigido e recompilado.
   - `/i8haunt status` respondeu corretamente via RCON: `Ativa: nao | Proxima manifestacao em: 118m55s | total=0 | formas: 10 (2/4/6/8/10 por nivel)`.
   - A instância temporária foi encerrada e apagada.
3. **Não testado com jogador real conectado** (não há como simcular um cliente/log-in aqui sem mexer no servidor). Por isso o comando `/i8haunt test` existe: você valida o visual, a distância e o desaparecimento ao olhar com players reais.

---

## 10. Pontos de atenção / decisões que você pode querer mudar

- **Mundos**: por padrão só aparece em `world` (não aparece no `hub`, `bosses`, `bosses_arenas`, `bosses_ilhas`). Se quiser que apareça também no Nether/End ou noutros mundos, adicione em `placement.allowed-worlds`.
- **Distância 48–96 blocos**: é longe o suficiente para não incomodar nem interagir, mas dentro do alcance de renderização para a silhueta ser avistada de longe. Se quiser mais longe, aumente `min-distance` e `max-distance` juntos.
- **Nome visível**: `entity.show-name: true` faz o nick `I8` aparecer sobre a cabeça quando o jogador olha (por fração de segundo antes de sumir). Mude para `false` se quiser só a silhueta.
- **Linha de visão obrigatória**: garante que o I8 só apareça onde *pode* ser visto (senão o "some ao ver" nunca dispararia). Em cavernas fechadas/escuras sem linha de visão livre, a tentativa é reposicionada ou adiada.
- **Partículas**: são efeitos visuais client-side, não modificam blocos —— consideradas compatíveis com "0% de atuação no mundo", mas se você quiser **zero partículas também**, basta `particles.enabled: false`.
- **Som de surgimento** toca na forma `solitario`? **Não**: na forma #1 não há nem partículas nem som ao aparecer, exatamente "aparecendo normalmente sem efeito". O som de *desaparecimento* (`vanish-sound`) é um efeito global compartilhado de "sumiu assim que o player olhou" se quiser desativá-lo até para a forma #1, diga que eu ajusto.
- **Quais formas têm som ao aparecer:** só as marcadas na tabela (`observador`, `pilar_de_sangue`, `cruz_flutuante`, `pisca_pisca`, `circulo_de_sangue`, `procissao`); `solitario`, `cinco_em_fila`, `ge_meos` e `triangulo_silencioso` aparecem em silêncio.
- **Compatibilidade**: exige Paper 26.3 (MC 26.3), mesmo do servidor. Não funciona em Spigot/CraftBukkit nem em versões antigas.

---

## 11. Como instalar **após sua confirmação**

1. Copiar `C:\Users\Kayky\Documents\Projeto Padrão\I8Haunt\build\I8Haunt-1.0.0.jar` para `E:\LLSMP\LagLegal\server\plugins\I8Haunt-1.0.0.jar`.
2. Avisar os jogadores no chat e reiniciar o servidor (ou usar `/plugman` se houver, mas não há; reinício é o caminho limpo).
3. Editar `plugins\I8Haunt\config.yml` se quiser ajustar distância/sons/partículas e rodar `/i8haunt reload`.
4. Testar com `/i8haunt test [jogador]`, olhar para o I8 e conferir que ele some na hora com som; conferir `/i8haunt status`.

**Aguardando sua confirmação para subir no servidor.**
