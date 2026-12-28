# 🎙️ ROTEIRO DE DUBLAGEM — Boss Fight: **I8, Coro das Almas**

> **Conceito vocal:** O **I8** não é uma criatura só — ele é **um coro de várias almas falando em uníssono**.  
> Todos os nomes de arquivo abaixo **já estão mapeados** no plugin (`I8VoiceManager.java`) e no `resource-pack-template/assets/i8boss/sounds.json`. Basta gravar, aplicar o efeito, exportar em **`.ogg` (Vorbis, mono ou estéreo, 44.1 kHz)** e colocar em `assets/i8boss/sounds/voice/`.

---

## 🎛️ Receita de Pós-Produção ("Várias Almas Falando Juntas")

No **Audacity**, **Reaper**, **FL Studio** ou **Adobe Audition**:
1. Grave **3 camadas** da mesma fala:
   - **Voz principal (0 dB, centro)**: tom calmo, frio e ameaçador — devagar, com pausas.
   - **Voz grave (-6 dB, pan -30%)**: pitch **-4 a -6 semitons** (alma mais antiga/sombria).
   - **Voz aguda/sussurrada (-9 dB, pan +30%)**: pitch **+3 a +5 semitons** ou gravada sussurrando, levemente **adiantada ou atrasada em 20–45 ms**.
2. Aplique em todas juntas (bus master):
   - **Reverb de catedral/caverna** (Decay: 3.5s–5.0s, Wet: 35–45%).
   - *(Opcional, épico)* **Reverse Reverb** antes das falas dramáticas (`intro_1`, `phase2_start`, `phase3_start`, `enrage`, `last_breath`).
   - **Chorus leve** (para multiplicar a sensação de multidão) + compressão suave + normalizar para **-1 dB**.
3. Exporte cada arquivo como **`.ogg`** com o **nome exato** da tabela abaixo!

---

## 📜 Falas — Abertura & Fase 1 (*O Despertar das Almas*, 100%–66% HP)

| Arquivo `.ogg` | Gatilho | Interpretação / Emoção | Fala Exata |
|---|---|---|---|
| `portal_open.ogg` | Ao usar o **Selo do I8** no **Ovo do Dragão** e abrir a Fenda do Vazio | Sombrio, monumental, eco longo anunciando o despertar | *"Vocês quebraram o último selo... o Ovo do Dragão ecoou até nós."* |
| `intro_1.ogg` | Logo que a contagem termina | Lento, quase um sussurro coral ecoando no vazio | *"Vocês... finalmente ousaram entrar no nosso silêncio."* |
| `intro_2.ogg` | ~3,5s depois da `intro_1` (trovão) | Mais pesado, ameaçador, todas as vozes crescendo | *"Nós observávamos de longe. Agora... não há mais para onde olhar."* |
| `elem_lightning.ogg` | Ataque ⚡ Tempestade Elétrica | Frio, eco metálico, seco | *"Os céus partem por nós!"* |
| `elem_fire.ogg` | Ataque 🔥 Anel de Fogo | Rouco, ardente, reverberando | *"Que as cinzas lembrem seus nomes!"* |
| `elem_earth.ogg` | Ataque 🪨 Pilares / Impacto de Terra | Bem grave, lento, pesado | *"A terra se curva... e esmaga."* |
| `elem_air.ogg` | Ataque 🌪️ Rajada / Puxão de Ar | Sussurrado, etéreo, passando de um lado pro outro | *"Respirem fundo. Pode ser o último ar."* |
| `teleport_taunt.ogg` | Teleporte atrás do jogador | Súbito, bem próximo, sussurro quase no ouvido | *"Atrás de você..."* |
| `raid_1.ogg` | Aos 80% HP (1ª raid de Wither Skeletons) | Invocação solene, vozes sobrepostas | *"Despertem, perdidos. Alimentem nosso coro!"* |

---

## ⛈️ Falas — Fase 2 (*Tempestade do Vazio*, 66%–33% HP)

| Arquivo `.ogg` | Gatilho | Interpretação / Emoção | Fala Exata |
|---|---|---|---|
| `phase2_start.ogg` | Chegar em 66% HP | **Explosão vocal**, irritação ancestral, distorção leve | *"CHEGA! Vocês ferem a casca... mas somos INFINITOS!"* |
| `phase2_shield.ogg` | 4 Cristais das Almas surgem | Desafiador, risada abafada no fundo | *"Quebrem os quatro altares, se conseguirem suportar a tempestade!"* |
| `shield_break.ogg` | Jogadores quebram os 4 cristais | Grito rasgado em várias vozes, pânico breve | *"NÃO! Nossas vozes...!"* |
| `phase2_raid.ogg` | Invocação de Blazes/reforços | Comandando um exército | *"Venham, ecos do vazio. Devorem os invasores!"* |
| `phase2_meteor.ogg` | Chuva de Meteoros | Grandioso, eco longo | *"O céu inteiro cairá sobre vocês!"* |

---

## 💀 Falas — Fase 3 (*Coro das Mil Almas*, 33%–0% HP)

| Arquivo `.ogg` | Gatilho | Interpretação / Emoção | Fala Exata |
|---|---|---|---|
| `phase3_start.ogg` | Chegar em 33% HP (Escuridão total) | **Clímax!** Caótico, 4+ camadas de vozes em uníssono | *"AGORA VOCÊS OUVIRÃO TODAS AS NOSSAS ALMAS!"* |
| `phase3_clones.ogg` | 3 clones falsos do I8 aparecem | Duplo/eco indo da esquerda pra direita (stereo) | *"Qual de nós é real? TODOS nós somos."* |
| `clone_hit.ogg` | Jogador bate num clone falso | Risada distorcida + deboche | *"Hahaha... apenas uma sombra!"* |
| `combo_vortex.ogg` | Combo 🌪️+⚡ Vórtice Elétrico | Acelerado, frenético | *"Vórtice Elétrico! Nada escapa do vento!"* |
| `combo_eruption.ogg` | Combo 🔥+🪨 Erupção Sísmica | Trovejante, grave | *"Erupção Sísmica! Ardam sob o chão!"* |
| `blink_strike.ogg` | Teleporte rápido com ataque | Seco, rápido, cruel | *"Lento demais..."* |
| `enrage.ogg` | Chegar em 15% HP (Fúria final) | Desesperado, fúria máxima, muito reverb | *"SE NÓS CAIRMOS, VOCÊS VÃO JUNTO!"* |

---

## 🏆 Falas — Desfecho

| Arquivo `.ogg` | Gatilho | Interpretação / Emoção | Fala Exata |
|---|---|---|---|
| `player_down.ogg` | Um jogador morre na arena | Sombrio, satisfeito | *"Mais uma alma se junta ao coro..."* |
| `last_breath.ogg` | HP do I8 chega a 0 | As vozes vão **falhando e se separando** uma a uma | *"NÃO... NÃO PODE... ACABAR..."* |
| `victory.ogg` | ~2,7s depois da `last_breath` | Calmo, aliviado, eco desaparecendo devagar | *"O silêncio... enfim... voltamos a descansar."* |
| `defeat.ogg` | Todos os jogadores morrem / saem | Frio, eco final aterrador | *"Fiquem. Agora vocês também pertencem a este lugar."* |

---

## 📦 Como enviar os áudios depois
Quando gravar os 25 `.ogg`, basta colocar em `boss-fight/resource-pack-template/assets/i8boss/sounds/voice/` (ou me enviar aqui) que eu empacoto tudo, atualizo o `SHA-1` e configuro o envio automático do Resource Pack no servidor!
