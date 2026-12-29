---
navigation:
  parent: "category-realty.md"
  title: "Configurar posicionamento"
  icon: "minecraft:compass"
  position: 30
---

# Configurar posicionamento

<ItemImage id="minecraft:compass" scale="2" />

Use os controles da prévia para mover, girar ou espelhar o esquema. Escolha **Configurações de velocidade** para comparar ritmo de colocação e preço de mão de obra em novos pedidos. Pedidos antigos mantêm suas tarifas salvas.

| Modo | Blocos/s | USDT por bloco |
| --- | --- | --- |
| Lenta | 4 | 5 |
| Normal | 10 | 15 |
| Rápida | 50 | 35 |
| Muito rápida | 200 blocos/s a 20 TPS, em lotes | 75 |
| Instantânea | Começa sem espera intencional; até 750 colocações por tick do servidor conforme o limite de tempo do lote | 150 |

Use uma seta de posicionamento para mover um bloco, ou segure **Shift** e clique para mover dez. Isso move o esquema, não o jogador. O limite de posicionamento continua valendo.

## Ler a prévia antes de construir

Fechar a lista de materiais aberta no posicionamento volta à mesma prévia, não ao menu do notebook. Use **Voltar** na própria tela de posicionamento para sair dela.

| Contador | O que acontece nessa célula |
| --- | --- |
| Colocar | Um novo bloco entra no mundo. Inclui substituições. |
| Remover | O bloco antigo é limpado e a célula continua vazia. |
| Substituir | Um bloco antigo é trocado por um novo. Já está em **Colocar**; não some novamente. |

Mantenha o botão central do mouse para olhar ao redor e use as teclas habituais de movimento e salto. Mover o jogador não move o esquema. Se você se moveu assim, **Voltar** fecha a prévia em vez de reabrir o notebook. Sair da área de prévia de 500 blocos também a fecha. Isso não amplia o raio de construção permitido.

## Modos de substituição

**Substituir blocos** altera blocos existentes apenas onde o esquema coloca algo. **Substituir totalmente** também pode limpar células explicitamente registradas como ar. Uma célula omitida de uma estrutura `.nbt` não é ar explícito. Um material oculto também não vira ar. Blocos ignorados também não viram ar.

Ambas as opções de substituição podem destruir blocos. Leia a revisão separada antes de confirmar a substituição total. Blocos com dados armazenados e posições protegidas continuam sendo verificados. Ambas as opções de substituição permitem remover um baú simples vazio ou barril somente após o servidor verificar que não contém itens, tabela de saque, nome personalizado, trava nem outros dados armazenados. Camas vanilla desocupadas podem ser removidas se ambas as metades estiverem incluídas no plano confirmado e forem permitidas pelo servidor. Mesas de encantamento simples, sinalizadores sem configuração, sinos e detectores de luz solar também são elegíveis se não tiverem dados protegidos e não estiverem em uso. Baús duplos e outras entidades de bloco não aprovadas permanecem protegidos. A verificação é repetida antes da remoção; posições protegidas permanecem protegidas.

[Encomendar uma construção](realty.md) · [Índice do guia](index.md)
