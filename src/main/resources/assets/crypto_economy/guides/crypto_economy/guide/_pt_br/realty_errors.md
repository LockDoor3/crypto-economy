---
navigation:
  parent: "category-realty.md"
  title: "Erros de construção"
  icon: "minecraft:barrier"
  position: 40
---

# Erros de construção

<ItemImage id="minecraft:barrier" scale="2" />

**Arquivo ausente ou ilegível:** abra a pasta de esquemas da instância atual, descompacte o arquivo, confira o formato e atualize. Um arquivo ou esquema grande demais pode ser recusado durante a leitura.

**Área bloqueada:** mova a prévia para terreno gerado e carregado dentro do raio permitido e da borda do mundo. Saia do caminho se a prévia intersectar seu jogador. O mod verifica posições ocupadas, blocos protegidos e armazenamento antes de construir.

**Materiais ou fundos:** materiais não pesquisados na Loja aparecem como faltantes, mas não impedem um pedido. Pesquise-os para continuar suas colocações. Para blocos elegíveis sem preço, forneça o item correspondente ou oculte o material. Se o orçamento mudou, reabra-o ou atualize-o e confira o novo total antes de confirmar. Outra obra ativa também pode impedir uma nova.

**Limites de tamanho:** padrões de 5.000.000 alterações de blocos, 10.000.000 células inspecionadas da área e 5.000.000 células importadas incluindo ar. Configurações do servidor podem elevá-los até 250.000.000 / 500.000.000 / 50.000.000. Arquivo compactado e NBT decodificado têm padrão de 16 / 256 MiB e podem ser elevados a 1.024 / 16.384 MiB. Limites efetivos dependem da memória heap da JVM. Alcance de posicionamento a partir do ponto de compra continua sendo no máximo 500 blocos.

**Construção aguardando:** confira em **Minhas construções** se há pausa manual, presença do jogador e chunks carregados. Clique em **Aguardando materiais** ou abra **Materiais faltantes** pelo pedido ativo. Use **Retirar do inventário** com itens simples correspondentes para completar a quantidade reservada / necessária, ou continue explicitamente sem a quantidade faltante. Carregar os itens não reabastece a reserva por si só, e o mod não os compra automaticamente.

**Bloqueada ou aguardando estoque:** um bloco inesperado pausa o pedido ativo sem reembolsar nem consumir essa colocação. Restaure a área confirmada para retomar ou cancele explicitamente. O proprietário do pedido recebe um aviso privado no chat do jogo, não uma mensagem pública. A conclusão bem-sucedida ainda exibe o nome e custo da construção com seu som, sem uma mensagem de conclusão no chat.

**Recuperação necessária:** se um registro restaurado de material ou colocação não puder ser verificado, o pedido mantém sua vaga no único compartimento de construção ativa do mundo. Não continua colocando blocos nem emite reembolso automático. Não é uma pausa manual: não faça um segundo pedido nem exclua o primeiro. Guarde o backup do mundo para o administrador.

**Desativado no servidor:** o botão Imóveis indisponível reflete uma configuração do servidor, não um problema de saldo. Um operador pode verificar `/crypto_economy settings realty`; adicione `on` ou `off` para alterá-la. Desativar acesso não cancela pedidos aceitos. Com JARs idênticos no cliente e servidor, ativar Imóveis permite importação local de esquemas por geometria canônica limitada; permissões e limites do servidor continuam valendo.

## Ler o aviso de pausa

O aviso privado no chat identifica a causa real com mais precisão que o estado amplo “bloco no caminho”. Uma entidade viva que bloqueia inclui nome/tipo, coordenadas reais e coordenadas do bloco pretendido; afaste a entidade. Um aviso de suporte ausente identifica o bloco anexado e a posição do suporte necessária. Se o suporte for outra colocação planejada, a construção ordena primeiro dependências não pagas sem alterar o prefixo já pago. Se o suporte estiver ausente após sua colocação ser concluída, restaure-o se permitido pelo plano em vez de quebrar blocos não relacionados. Suporte cíclico ou não pesquisado permanece pausado sem novas cobranças. Água/lava corrente não exige limpeza; fontes reais, conteúdos protegidos e células confirmadas alteradas permanecem protegidos. Faça backup do mundo antes de substituir uma versão do mod: um pedido ativo pode registrar um novo ponto de recuperação de ordem de dependências que uma versão anterior talvez não entenda. A mensagem tem limite de frequência; uma obra pausada mantém seu ponto de recuperação e fundos reservados. Nunca force a remoção de blocos nem descarte o ponto de recuperação para contornar a verificação.

Se a colocação de uma fonte de água em pedido antigo for bloqueada por magma ou areia das almas ao lado de um pistão grudento, o mecanismo pode ter deslocado seu próprio bloco para a futura coluna de água. Não remova o bloco às cegas: ele pode ser uma parte já paga do elevador. Novos pedidos adiam seus próprios pistões recém-instalados; não alteram retroativamente um pedido antigo aceito. Um diário de colocação de pistões não verificável pausa o novo pedido em vez de presumir a propriedade do bloco.

[Encomendar uma construção](realty.md) · [Índice do guia](index.md)
