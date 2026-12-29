---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko liquida uma queda usando o compartimento inferior onde a ficha termina. O rótulo de um compartimento mostra seu fator de pagamento.

## Soltar uma ficha

1. Defina a aposta virtual, número de linhas e nível de risco. Confira os fatores mostrados nos compartimentos inferiores dessa configuração.
2. Inicie a queda. O trajeto da ficha é uma animação; o compartimento final é o que liquida a rodada.
3. Compare o resultado exibido com a aposta e confira a rodada liquidada no Histórico.

## Ler o pagamento de um compartimento

Para uma ficha, um fator abaixo de 1 devolve menos que a aposta; 1 devolve a aposta e acima de 1 devolve mais. A opção de 100 bolas lança um lote e cobra aposta por 99 bolas.

Fichas individuais ainda usam o intervalo existente de 200 ms, com até 30 fichas individuais em movimento. A espera compartilhada dos Jogos de azar configurada começa somente após a última ficha da série ser liquidada; não interrompe uma série ativa.

## Leitura relacionada

[Como os jogos funcionam](games.md)

[Jogos](category-games.md)
