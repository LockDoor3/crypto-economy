---
navigation:
  parent: "category-mining.md"
  title: "Pagamentos de mineração"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Pagamentos de mineração

<ItemImage id="minecraft:gold_nugget" scale="2" />

Um minerador produz uma moeda selecionada para seu destinatário escolhido. A moeda minerada não é vendida automaticamente por USDT.

Cada minerador copiado recebe identidade própria de mineração. Trabalho não pago copiado não é contado novamente; hardware, desgaste e configurações são mantidos. Mover normalmente um bloco preserva o período inacabado original quando ele corresponde ao registro do servidor.

## Ler a tela de pagamentos

| Valor | Significado |
| --- | --- |
| Produzido | Total de moeda gerada |
| Pago | Já creditado ao destinatário |
| Produzido − pago | Valor ainda aguardando crédito |

## Quando o saldo não muda

1. Na máquina, confira a moeda selecionada e o destinatário. No notebook, veja a mesma moeda em Pagamentos de mineração.
2. Aguarde uma janela completa de mineração: 1.200 ticks de jogo em execução são cerca de um minuto a 20 TPS. Um mundo pausado ou lento leva mais tempo real.
3. Compare produzido e pago, depois confira o saldo da moeda, não o de USDT. Para obter USDT, venda a moeda à vista.

Se o valor **Produzido** superar o **Pago**, algumas moedas podem pertencer a uma janela de mineração aberta. Se o crédito de uma janela concluída falhar, o minerador põe o crédito não pago na fila para outra tentativa após 600 ticks do mundo (cerca de 30 segundos a 20 TPS). Confira o [histórico de transações](exchange_history.md) do mesmo destinatário em vez de contar um valor na fila como disponível para gasto.

## Configurações de mineração do servidor

Em **Configurações do servidor → Mineração**, o multiplicador de pagamentos é 1× por padrão e pode variar de 0,1× a 100×. Ele afeta moedas recém-acumuladas de todos os mineradores, não consumo, desgaste, melhorias de velocidade/eficiência ou produção já acumulada. Desativar a mineração impede acúmulo, uso de FE e desgaste, e bloqueia novas negociações e pesquisas de equipamentos de mineração. Reativá-la mantém componentes instalados, pesquisa anterior e créditos pendentes.

## Exemplo: uma moeda, uma hora

Nas configurações padrão com energia contínua, uma RTX 2060 Super a 32 MH/s tem produção nominal de 0,01 BTC por hora. O ASIC a 96 MH/s tem três vezes essa produção nominal: 0,03 BTC. A produção real varia.


## Conquista de mineração

Somente pagamentos confirmados avançam as conquistas de mineração. O valor em USDT é fixado pela cotação no momento do pagamento; mudanças posteriores na corretora não o reavaliam. Pagamentos antigos sem cotação registrada não recebem valor presumido em USDT. Veja [Conquistas](achievements.md).

## Leitura relacionada

- [Corretora de criptomoedas](exchange.md)

[Mineração e pagamentos](category-mining.md)
