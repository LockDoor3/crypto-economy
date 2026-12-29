---
navigation:
  parent: "category-mining.md"
  title: "Minerador básico"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Minerador básico

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Comece com uma GPU funcional. Adicionar mais placas eleva a taxa de hash do minerador e a energia necessária por tick.

Funis e tubos de itens compatíveis podem inserir GPUs funcionais por qualquer lado, mesmo com o minerador ligado. Desligue o minerador para extrair uma GPU.

## Primeira partida

1. Forneça FE ao minerador e coloque uma GPU funcional em um compartimento de processamento.
2. Escolha uma moeda e confira o destinatário do pagamento antes de ativar a máquina.
3. Confira produção e energia juntas. Se o minerador continuar parando, verifique o fornecimento de FE e o modo de redstone.

## Dois exemplos sem modificações

| GPUs instaladas | MH/s | Total FE/t |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1.458 | 4.520 |

## Dimensionar a conexão de energia

Estes totais já incluem o consumo da estrutura de 20 FE/t. A reserva padrão de 35.000 FE armazena energia; não é a quantidade que o minerador produz ou necessita a cada tick.

## Produção nominal de mineração por hora

Uma moeda por vez, energia contínua, configurações padrão, sem melhorias e 20 ticks por segundo. Estes exemplos mostram moedas virtuais, não USDT nem pagamentos garantidos.

| Configuração | BTC / hora | ETH / hora |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Mineração de Netherita:** o minerador básico elegível do proprietário original comporta até 96 cartões de velocidade nas configurações padrão, em vez de 64; cartões 65–80 acrescentam 5 pontos percentuais cada ao consumo base (laranja), e 81–96 acrescentam 10 cada (vermelho). A reserva padrão não muda com conquistas. Veja [Conquistas](achievements.md).

## Leitura relacionada

- [Placas de vídeo](gpu.md)
- [Pagamentos de mineração](payouts.md)

[Mineração e pagamentos](category-mining.md)
