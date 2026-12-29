---
navigation:
  parent: "category-exchange.md"
  title: "Carteira simplificada: comprar e vender moedas"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Carteira simplificada: comprar e vender moedas

<ItemImage id="minecraft:gold_ingot" scale="2" />

O saldo em USDT é exibido integralmente, com agrupamento de dígitos, abaixo de 10 septilhões de USDT (10^25); a partir desse limite pode ser abreviado. Isso é apenas formatação visual.

## Sua primeira negociação à vista

1. Abra o notebook e escolha **Carteira**. Pressione **Comprar** e selecione uma moeda disponível para compra. Selecionar uma linha da moeda na carteira abre o gráfico; não cria uma ordem.

2. Insira o valor a gastar em USDT do jogo ou quanto da moeda escolhida deseja comprar. O outro campo é atualizado pela cotação atual. Confira os dois números e pressione **Comprar**.

3. Para vender, volte a **Carteira → Vender** e selecione a moeda. Insira quanto vender e confira o total em USDT antes de pressionar **Vender**. Somente o saldo livre pode ser vendido. Encontre suas negociações em **Histórico → À vista**.


## Ler a carteira

**Carteira total** inclui USDT do jogo e ativos que podem ser avaliados. Se uma cotação estiver ausente, o ativo fica fora do subtotal até o preço retornar; as moedas não desapareceram. O total é sempre exibido integralmente com agrupamento de dígitos, nunca abreviado. A variação de uma hora é um valor separado. Um traço indica que não há comparação adequada.

Moedas fixadas permanecem no topo da carteira e da lista Comprar. Vender mostra somente moedas com saldo livre positivo, mesmo que uma moeda oculta esteja fixada. Abra uma moeda para examinar seu gráfico (dia, semana, mês ou ano) ou fixá-la. **Enviar** abre uma transferência para outro jogador, não uma venda.


Clique no ícone da moeda ou texto do preço no cabeçalho do gráfico simplificado para abrir o mesmo diálogo de informações usado pelo botão Info avançado. Isso não inicia negociação nem muda a fixação.

## Alternar modos

Escolha **Configurações → Modo avançado** para ordens limite e futuros. Ambos os modos usam a mesma carteira e o mesmo histórico do jogo. Compras à vista não usam alavancagem.

A interface memoriza a navegação, períodos dos gráficos e controles de ordens. Valores digitados e transações não enviadas não são retomados automaticamente.


## Recompensa da conquista da Corretora

Corretora de Netherita conquistada remove a taxa das transferências entre jogadores do proprietário e eleva o limite pessoal de futuros de 125× para 150×. Transferências normais usam taxa de 2% (arredondada para baixo na precisão do ativo); a recompensa não altera preços de negociação nem taxas de outros jogadores. Veja [Conquistas](achievements.md).

Cotações de criptomoedas em tempo real estão ativadas por padrão no servidor. Uma breve falha de transporte mantém preços já confirmados por no máximo a janela de atualidade configurada (10 segundos por padrão, incluindo o limite). Pares à vista com baixa atividade podem ser reconfirmados por uma observação oficial recente com o mesmo ID e preço da última negociação. Futuros mantêm o último preço efetivamente negociado usando uma observação do provedor verificada e ainda exigem um preço de marcação atualizado independentemente. O horário original da transação é preservado. Uma resposta falha, antiga ou contraditória não renova a confirmação. Pares pausados e confirmações expiradas não podem autorizar ordens; últimos preços aceitos ou preços de referência incluídos passam a ser apenas informativos. Um mundo novo sem rede usa preços de referência incluídos até os dados em tempo real se recuperarem. Depois de duas confirmações recentes do fluxo à vista, ordens pendentes são verificadas mesmo se o preço permanecer igual. Respostas atrasadas não substituem preços aceitos mais novos. Um administrador pode desativar explicitamente as cotações em tempo real para compras/vendas comuns à vista com preço fixo; ordens avançadas à vista e Futuros permanecem indisponíveis.

O mod solicita metadados à vista somente para suas 20 moedas compatíveis, compacta respostas de mercado e limita o tempo de espera da rede. Uma expiração de transporte ou reinicialização da conexão pode alternar uma vez para outro host oficial Binance Spot; restrições do provedor, limites de taxa, respostas inválidas e solicitações canceladas nunca acionam essa alternância. Alternâncias bem-sucedidas mantêm a fonte oficial de preços durante a sessão atual.

Durante uma conexão temporariamente congelada, o histórico de velas já carregado permanece visível na mesma carteira aberta. Moeda, mercado, intervalo e posição de rolagem histórica selecionados são mantidos. Nenhuma vela nova é inventada; o carregamento de mais histórico é retomado após a recuperação. Desativar explicitamente as cotações em tempo real mantém o comportamento de preços fixos existente.

## Leitura relacionada

- [À vista: negociar moedas a mercado ou com limite](exchange_spot.md)
- [Futuros: abrir e fechar posição](exchange_futures.md)
- [Carteira: fundos livres, reservas e posições](exchange_portfolio.md)
- [Histórico: encontrar uma transação](exchange_history.md)
- [Pagamentos de mineração](payouts.md)

[Guia da Carteira](category-exchange.md)
