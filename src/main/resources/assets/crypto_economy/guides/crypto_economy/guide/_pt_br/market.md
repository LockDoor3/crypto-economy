---
navigation:
  parent: "category-shop.md"
  title: "Interfaces de Mercado"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Interfaces de Mercado

Com o Jade opcional instalado, apontar para uma Interface de Mercado, Interface ME, minerador básico, minerador ASIC ou qualquer metade de um minerador servidor com proprietário revela o proprietário real do bloco em verde. Ele não é o destinatário do pagamento de mineração. O mod também funciona sem Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Uma Interface de Mercado compra estoque para seu proprietário e vende mercadorias elegíveis de entrada. Sua amostra indica o que comprar; a amostra em si não é estoque de venda.

**Tanto a Interface de Mercado comum quanto a avançada podem comprar e vender um item somente depois que o proprietário do bloco o pesquisar na Loja. Se o item não estiver pesquisado, nem compra nem venda funcionará.**

Ambas as interfaces usam as regras de venda da Loja: apenas mercadorias sem danos, incluindo durabilidade interna completa de GPUs e cassetes de mineração. Um item encantado elegível rende o preço base do catálogo, sem adicional. Itens sem preço e dados ou conteúdos personalizados incompatíveis continuam excluídos; amostras de compra e pesquisa não mudam.

## Quem possui o bloco?

O jogador que coloca qualquer interface é seu proprietário. Ela verifica a pesquisa desse jogador na Loja, credita vendas à sua carteira e financia compras com ela. Somente o proprietário pode mudar a amostra ou as configurações. Começar a minerar o bloco mostra o nome do proprietário acima da barra de atalhos.

Outro jogador não pode minerar sua interface com a mão nem com uma ferramenta. Como proprietário, use uma picareta para minerar mais rápido; a mão também funciona. A interface avançada tem a dureza de pedra. Se uma negociação ainda estiver pendente, espere que termine antes de quebrar o bloco.

O item da interface derrubada exibe o proprietário anterior em verde. Colocá-lo novamente atribui o novo jogador como proprietário; esse nome cosmético não transfere a carteira ou configurações antigas.

## Escolher uma interface

| Bloco | Entrada / saída | Meta de estoque até |
| --- | --- | --- |
| Comum | 1 / 1 | 64 |
| Avançada | 9 / 9 | 576 |
| ME | Catálogo somente leitura / extração | Quantidade comprável atual |

## Configurar reposição

1. Coloque o item desejado no compartimento de amostra. Defina uma meta de estoque que caiba em sua saída e orçamento.
2. Confira Compra depois de escolher ou substituir uma amostra. Ative quando estiver pronto para o bloco gastar USDT. Venda controla mercadorias de entrada separadamente.
3. Se a reposição parar, confira pesquisa, saldo, espaço de saída e estoque atual comparado à meta.

Se o bloco não conseguir reconciliar uma compra ou venda restaurada com o recibo da carteira, reterá essa operação. Não entrega outra compra nem devolve estoque de venda por suposição. Peça ao administrador para conferir o bloco; quebrá-lo não é uma etapa de recuperação.

## Repetir uma configuração

Um cartão de configuração copia a amostra, meta e interruptores. Não duplica itens na saída nem dinheiro da carteira.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Interface de Mercado ME

Compras começam desativadas em toda nova colocação. Clique com o botão direito, com ambas as mãos vazias, no bloco como proprietário para ativar ou desativar as compras. Enquanto desativado, nenhum estoque disponível é exposto e nenhuma compra nova é aceita. O interruptor é salvo com o bloco colocado, mas não é transferido ao próximo proprietário pelo item derrubado. Redes de armazenamento e tubos não fornecem identidade de jogador à interface de itens geral: proteja o bloco ativado e a rede conectada contra acesso não autorizado, pois a automação conectada gasta a carteira de quem colocou o bloco.

Uma transação comum cancelada só pode remover seu próprio último registro de reserva não confirmada comprovado quando nada o sucede; nenhuma compra, transação histórica ou reserva incerta é removida. Cancelamentos intercalados mantêm seus registros persistentes de liberação. Um limite de segurança de 250.000 cancelamentos retidos fora do fim pausa novas reservas genéricas, não AE2 nem operações de carteira não relacionadas; reservas existentes ainda podem ser liquidadas. Limites de gravação por tick protegem a capacidade de resposta do servidor; solicitações diretas de AE2 extraem no máximo a quantidade representável em uma operação, mesmo quando a quantidade exibida no catálogo é maior. Se recuperação for necessária, peça a um operador autorizado para inspecionar os registros em vez de editar o diário.

A Interface de Mercado ME é um catálogo virtual da Loja somente para extração. Conecte um barramento de armazenamento ME do AE2 ou outro sistema de automação de itens compatível a qualquer face. Em AE2, use um barramento de armazenamento por catálogo virtual do proprietário em uma rede: múltiplas conexões podem somar as mesmas quantidades disponíveis, mas não podem gastar a carteira compartilhada duas vezes. AE2 é opcional; a capacidade de itens comum do NeoForge está disponível sem ele. A prévia de itens do Jade pode ler essa capacidade sem comprar nada.

Somente itens atualmente elegíveis e pesquisados por quem colocou o bloco são oferecidos. A quantidade exibida é a que o USDT disponível do proprietário pode comprar ao preço atual da Loja; todos os itens e interfaces compartilham a mesma carteira, portanto essas quantidades separadas não podem ser compradas simultaneamente. Pacotes indivisíveis com frações de centavo são vendidos apenas como pacotes inteiros, sem arredondamento de preços. Inserções e vendas são recusadas. Não há inventário físico nem saldo independente para duplicar.

Consultas simuladas do AE2 não fazem compras. Outros clientes de itens transacionais reservam o preço exato antes de uma extração provisória; um cancelamento normal o libera e somente uma extração confirmada se torna compra. O servidor limita solicitações reais e provisórias por tick para proteger o desempenho. Em uma interrupção, uma transferência incerta não paga/não entregue nunca é presumida pelo armazenamento externo: uma reserva não resolvida persistente é mantida para um operador resolver. Nenhum mod pode garantir que um mod de armazenamento separado tenha salvado independentemente um item transferido após falha. Um administrador pode inspecionar reservas contestadas com `/crypto_economy me_market recovery list` e resolver um resultado comprovado com os comandos de confirmação obrigatória de captura/liberação.

Somente o proprietário pode quebrar o bloco com a mão; a automação usa sua carteira. Um bloco derrubado mostra seu proprietário anterior em verde, assim como as interfaces comum e avançada; um novo jogador que o coloca se torna proprietário. O bloco novo pode ser desativado independentemente na configuração do servidor.

Fabrique uma Interface de Mercado ME usando quatro Interfaces de Mercado Avançadas (cantos), três barras de netherita, uma estrela do Nether (centro) e uma placa-mãe do notebook (centro inferior). Se pedra estiver pesquisada e custar 0,01 USDT, saldo de 0,64 USDT expõe 64 pedras. Todo item elegível segue a mesma regra.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Leitura relacionada

- [Pesquisar, comprar e vender](shop.md)
- [Cartão de configuração](config_card.md)

[Loja e automação](category-shop.md)
