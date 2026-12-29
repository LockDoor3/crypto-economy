---
navigation:
  parent: "category-shop.md"
  title: "Pesquisar, comprar e vender"
  icon: "minecraft:emerald"
  position: 120
---

# Pesquisar, comprar e vender

<ItemImage id="minecraft:emerald" scale="2" />

Um preço informa quanto custa um item. A marca de pesquisa informa se você pode comprá-lo. São duas verificações separadas.

Com Jade instalado no cliente, ao olhar para um bloco, o valor na loja e seu próprio estado de pesquisa (marca verde ou cruz vermelha) são exibidos logo abaixo do nome. Blocos sem preço não exibem essa linha. Nas configurações do cliente, os preços de blocos no Jade podem ser ativados ou desativados independentemente dos preços fora da loja.

O saldo em USDT é exibido integralmente com agrupamento de dígitos até um trilhão de USDT (10^12) inclusive; é abreviado somente acima desse limite. Isso é apenas formatação visual.

## Da busca à compra

1. Encontre o item pelo nome ou categoria. Confira o preço unitário e a marca de pesquisa.
2. Se bloqueado, abra suas condições de pesquisa. Itens comuns podem aceitar uma pilha completa ou um item mais uma taxa. Equipamentos especiais podem ter sua própria taxa e requisito.
3. Ao desbloquear, escolha quantidade e confira o total antes de pagar.

Coloque qualquer conteúdo do cursor em um compartimento antes de iniciar compra, pesquisa ou venda na Loja. Você ainda pode mover itens entre compartimentos normalmente.

Um clique normal em cartão de item pesquisado compra **um item para seu inventário principal**, não para o cursor. Shift + clique compra até uma pilha, limitado por fundos, espaço e lotes inteiros com preço. Para escolher a quantidade, Ctrl + clique no cartão; use quando um item não puder ser precificado em centavos inteiros.

## Por que este preço?

O preço das receitas compara o custo dos ingredientes por item produzido, não apenas por fabricação. A rota válida mais barata prevalece, salvo preço fixo ou substituição de preço do mundo.

Se um preço unitário derivado for inferior a um centavo, não há oferta ou pesquisa automática listada para esse resultado. Um preço fixo explícito ou substituição do preço do mundo ainda pode definir uma oferta. A Loja memoriza categoria, ordenação e filtro de somente pesquisados.

## Vender sem confundir os atalhos

Coloque um item elegível pesquisado no compartimento de venda para venda manual. Shift + clique esquerdo em pilha vendável do inventário é um atalho de venda, não uma maneira de movê-la para armazenamento.

**O que posso vender?** Compartimento de venda manual, venda rápida e venda automática exigem item sem danos. Uma GPU ou cassete de mineração também precisa de sua durabilidade interna completa. Por exemplo, uma espada encantada elegível com durabilidade completa é vendida exatamente pelo preço de catálogo da espada: encantamentos não acrescentam bônus. O item já deve ter preço, e outros dados como nome personalizado ou conteúdo armazenado ainda devem corresponder à amostra do catálogo. A pesquisa usa suas regras existentes.

## Se uma venda estiver aguardando

Se uma venda exceder o limite de saldo em USDT virtuais, seus itens ficam reservados até caber o pagamento integral; a Loja não os retira pela segunda vez. Uma venda interrompida que não pode ser verificada continua retida. Outras negociações na Loja desse jogador aguardam a venda pendente; outros jogadores e aplicativos não são bloqueados.

## Redefinir pesquisa

Um jogador com trapaças ativadas em mundo individual ou nível de permissão de operador 2 ou superior no servidor pode alterar a própria pesquisa. `/crypto_economy shop unlearn minecraft:stone` esquece pedra; `/crypto_economy shop unlearn *` limpa toda **a sua** pesquisa na Loja. Nenhum comando vende itens ou emite reembolso. Outros jogadores mantêm suas pesquisas.


## Conquista da Loja e visibilidade

O filtro Não pesquisado também mostra itens sem preço. No JEI, Ocultar grupo ao lado de Salvar é reversível e mantém os itens ocultados manualmente. Desativar a Mineração remove GPUs, cassetes, mineradores, mineradores servidores e melhorias relacionadas da Loja; o histórico de pesquisa permanece. Com Loja de Netherita conquistada, pesquisa comum de pilha de 64 exige 16 itens e o adicional de item avulso equivale a um em vez de quatro itens. Pesquisas especiais e preços de compra/venda permanecem inalterados. Veja [Conquistas](achievements.md).

O Ghast seco fica intencionalmente sem preço no Minecraft 26.3; sua receita não gera novamente um preço na Loja.

Foguetes de artifício comuns com Voo 1, 2 e 3 têm preços separados baseados nos ingredientes reais da receita; sua pesquisa é compartilhada. Foguetes com efeitos de explosão ou dados personalizados incompatíveis não são negociados.

Abra o Histórico para ver as transações confirmadas da loja. Tudo reúne compras e vendas; são mantidos até 100 grupos por direção. Transações com o mesmo ID de item e direção nos 60 segundos fixos a partir da primeira transação são agrupadas com quantidades e valores totais exatos. Os pagamentos continuam sendo imediatos. Dados antigos ou indisponíveis podem deixar o histórico incompleto.

## Leitura relacionada

- [Interfaces de Mercado](market.md)

[Loja e automação](category-shop.md)
