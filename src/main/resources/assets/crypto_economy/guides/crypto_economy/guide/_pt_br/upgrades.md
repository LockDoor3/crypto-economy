---
navigation:
  parent: "category-hardware.md"
  title: "Cartões de melhoria"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# Cartões de melhoria

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

Cartões de melhoria alteram uma máquina existente. Não substituem a GPU ou cassete de que um minerador precisa para produzir.

## Escolher a melhoria para o problema

| Cartão | Escolha quando… |
| --- | --- |
| Velocidade | Tem energia sobrando e quer aumentar a produção |
| Eficiência | Consumo de energia é a limitação |
| Silenciador | Quer funcionamento mais silencioso |

Nas configurações padrão do servidor, cada cartão de velocidade acrescenta 2% da taxa de hash base. Mineradores básicos e ASICs aceitam até 64; o minerador servidor aceita até 96. Nas três máquinas, cartões 65–80 acrescentam 5 pontos percentuais cada ao multiplicador de energia base (laranja), e cartões 81 e acima acrescentam 10 pontos cada (vermelho). Cada cartão ainda concede o mesmo ganho de taxa de hash configurado. Até 16 cartões de eficiência reduzem o consumo em incrementos configurados (2% por padrão).

## Instalar uma pilha com a mão

Segure os cartões e use Shift + clique direito em um minerador básico, minerador servidor ou ASIC, mesmo em funcionamento. Apenas o número que couber é inserido; o restante fica na mão.

## Antes de acrescentar mais velocidade

Confira FE disponível e desgaste dos módulos primeiro. Compare a demanda exibida pela máquina antes e depois da alteração; aumentar a velocidade ajuda pouco se a energia continua falhando.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## Capacidade de Netherita

Com limites padrão, Mineração de Netherita conquistada pelo proprietário original aumenta um minerador básico e ASIC de 64 para 96 cartões de velocidade e um minerador servidor de 96 para 128. A propriedade é armazenada quando a máquina é colocada pela primeira vez e sobrevive à remoção/reinstalação comum ou transferência. As baterias padrão fixas são 35.000 / 20.000 / 150.000 FE para Básico / ASIC / Servidor, independentemente da vantagem. Veja [Conquistas](achievements.md).

## Leitura relacionada

- [ASIC ROCK](asic.md)

[Hardware](category-hardware.md)
