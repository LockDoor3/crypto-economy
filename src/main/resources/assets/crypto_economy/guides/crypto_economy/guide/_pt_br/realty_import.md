---
navigation:
  parent: "category-realty.md"
  title: "Importar um esquema"
  icon: "minecraft:paper"
  position: 10
---

# Importar um esquema

<ItemImage id="minecraft:paper" scale="2" />

Abra **Imóveis** no notebook em mundo individual, LAN ou servidor dedicado com a mesma versão do mod. Selecione **Pasta** para abrir `schematics/crypto_economy` no cliente. Em mundos compartilhados, somente a geometria canônica limitada dos blocos é enviada; o servidor valida seu acesso, área e preço. Transferências remotas estão limitadas a 32 MiB compactados e 256 MiB decodificados, até 16.777.216 células após o limite de memória (ou limites menores do servidor/heap).

Copie o arquivo descompactado para essa pasta e selecione **Atualizar**. Arquivos compatíveis: `.litematic`, `.schem` (Sponge), `.schematic` (Java MCEdit Alpha legado) e `.nbt` (estrutura Java). Arquivos ZIP não são importados.

O catálogo mostra o formato detectado, dimensões e uma prévia. Arquivos com o mesmo nome podem conter blocos diferentes.

Somente a grade de blocos é importada. Entidades, ticks agendados e dados de entidades de bloco (NBT) não são copiados. Por exemplo, um barril armazenado com itens no esquema é construído vazio. O arquivo original não é modificado. Alguns vasos de arquivos `.schematic` legados podem ficar vazios se a planta não for reconhecida. Um estado de bloco moderno `potted_*` preserva a planta. Estados restritos como cabeças de pistão, pistões em movimento, rocha-mãe, barreiras e blocos de comando são omitidos e não se tornam células de limpeza. Colunas de bolhas são importadas como água e colunas de bolhas existentes correspondem a fontes comuns de água. Novos planos omitem líquidos correntes e em queda sem transformar essas células em trabalho de demolição; estruturas são colocadas antes das fontes líquidas, e plantas aquáticas após as fontes. Pó de redstone começa com potência 0. Minecraft recalcula estados ativos de redstone sem alterar orientação, atraso ou modo.

A importação descarta o deslocamento de posicionamento original. O centro inferior do esquema aparece inicialmente um bloco acima do notebook; você pode movê-lo ou girá-lo antes de construir. Em esquemas com várias regiões, elas mantêm as posições relativas.

## Líquidos, trilhos e suportes

NBT bruto e Litematic/NBT compactados em GZIP são compatíveis. Esta versão (26.3) verifica o DataVersion do Litematic em relação à versão do Minecraft em execução. Outros formatos mantêm seus próprios limites compatíveis; arquivos mais novos não são automaticamente compatíveis.

Água/lava corrente e em queda são excluídas de novos planos, listas de materiais e limpeza. Estruturas secas vêm antes das fontes, depois plantas aquáticas; colunas de bolhas contam como água. Blocos anexados e trilhos respeitam suporte e orientação pretendida; anexos genuinamente sem suporte de novos pedidos são ignorados sem uso de material ou cobrança. Veja [Erros de construção](realty_errors.md).

Fogo comum e fogo das almas podem ser importados e colocados após seus blocos de suporte e líquidos. Pesquise primeiro pederneira: cada chama custa exatamente 0,01 USDT em materiais, além da mão de obra de colocação. A lista de materiais mostra o ícone de pederneira; a ferramenta não é consumida. Suportes inválidos existentes provocam pausa segura. Fogo vanilla pode se espalhar ou apagar conforme regras do mundo; acender por construção não cria automaticamente um portal do Nether. Pedidos previamente confirmados mantêm sua lista original de blocos.

IDs desconhecidos de blocos de mods ausentes em um esquema compatível são células protegidas: são listados, mas nunca colocados, cobrados nem usados como alvos de limpeza, mesmo no modo Total. Isso não amplia o DataVersion aceito. Esquemas sem blocos colocáveis são recusados e IDs numéricos desconhecidos do MCEdit legado nunca são presumidos. Para tochas de parede e anexos similares, suportes planejados são colocados automaticamente primeiro; quando não existe nem está planejado um suporte válido, o anexo impossível é ignorado sem cobrança nem itens derrubados e o restante do pedido continua.

Para novos pedidos, Imóveis registra os pistões que efetivamente instala no diário e adia seu movimento até a construção terminar ou ser cancelada. Isso permite colocar fontes de água antes que um pistão novo empurre magma ou areia das almas para sua coluna. Pistões preexistentes ou não relacionados não são desativados, e mecanismos adiados são verificados novamente por atualizações normais de energia do Minecraft quando seus chunks circundantes estão carregados. Pedidos antigos aceitos mantêm plano e comportamento originais.

[Encomendar uma construção](realty.md) · [Índice do guia](index.md)
