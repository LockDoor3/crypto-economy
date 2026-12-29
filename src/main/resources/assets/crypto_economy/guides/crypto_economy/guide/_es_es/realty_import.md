---
navigation:
  parent: "category-realty.md"
  title: "Importar un esquema"
  icon: "minecraft:paper"
  position: 10
---

# Importar un esquema

<ItemImage id="minecraft:paper" scale="2" />

Abre **Inmuebles** en el portátil en partida individual, LAN o un servidor dedicado con la misma versión del mod. Elige **Carpeta** para abrir `schematics/crypto_economy` en tu cliente. En mundos compartidos solo se envía la geometría canónica limitada de bloques; el servidor valida acceso, lugar y precio. Las transferencias remotas están limitadas a 32 MiB comprimidos y 256 MiB decodificados, como máximo 16 777 216 celdas tras el presupuesto de memoria (o límites inferiores del servidor y heap).

Copia el archivo descomprimido en esa carpeta y pulsa **Actualizar**. Archivos admitidos: `.litematic`, `.schem` (Sponge), `.schematic` (Java MCEdit Alpha antiguo) y `.nbt` (estructura de Java). No se importa un archivo ZIP.

El catálogo muestra formato detectado, dimensiones y vista previa. Los archivos con el mismo nombre pueden contener bloques diferentes.

Solo se importa la cuadrícula de bloques. No se copian entidades, ticks programados ni datos de entidades de bloque (NBT). Por ejemplo, un barril con objetos en el esquema se construye vacío. El archivo original no se modifica. Algunas macetas de archivos `.schematic` antiguos pueden quedar vacías si no se reconoce la planta. Un estado de bloque moderno `potted_*` conserva la planta. Estados restringidos como cabezas de pistón, pistones móviles, roca madre, barreras y bloques de comandos se omiten y no se convierten en celdas de despeje. Las columnas de burbujas se importan como agua y las existentes coinciden con fuentes de agua ordinarias. Los planes nuevos omiten líquidos que fluyen o caen sin convertir esas celdas en trabajo de demolición; las estructuras preceden a las fuentes de líquido y se colocan las plantas acuáticas después de las fuentes. El cable de redstone empieza con potencia 0. Minecraft recalcula los estados activos de redstone sin cambiar orientación, retardo ni modo.

La importación descarta el desplazamiento de colocación original. El centro inferior del esquema aparece inicialmente un bloque sobre el portátil; puedes moverlo o girarlo antes de construir. En esquemas multirregión, las regiones conservan sus posiciones relativas.

## Líquidos, raíles y soportes

Se admiten NBT en bruto y Litematic/NBT comprimidos con GZIP. Esta compilación (26.3) comprueba DataVersion de Litematic contra la versión de Minecraft en ejecución. Los otros formatos conservan sus propios límites compatibles; los archivos más nuevos no son automáticamente compatibles.

El agua y lava que fluyen o caen se excluyen de planes nuevos, listas de materiales y despeje. La estructura seca precede a las fuentes y luego a las plantas acuáticas; las columnas de burbujas cuentan como agua. Elementos acoplados y raíles respetan soporte y orientación prevista; los elementos realmente inválidos sin soporte de pedidos nuevos se omiten sin consumo de material ni cobro. Consulta [Errores de construcción](realty_errors.md).

El fuego normal y de almas se puede importar y colocar después de sus bloques de soporte y líquidos. Investiga el mechero primero: cada llama cuesta exactamente 0,01 USDT de materiales, además de mano de obra de colocación. La lista de materiales muestra el icono del mechero; la herramienta no se consume. Los soportes existentes no válidos pausan de forma segura. El fuego vanilla puede propagarse o apagarse según las reglas del mundo; la ignición de construcción no crea automáticamente un portal del Nether. Los pedidos confirmados anteriormente conservan su lista de bloques original.

Los ID de bloque desconocidos por mods ausentes en un esquema admitido son celdas protegidas: se enumeran pero nunca se colocan, cobran ni se usan para despejar, ni siquiera en modo Completo. Esto no amplía la DataVersion compatible. Los esquemas sin bloques colocables se rechazan y nunca se adivinan los ID numéricos antiguos de MCEdit desconocidos. Para antorchas de pared y elementos similares, se colocan automáticamente primero los soportes previstos; cuando no existe ni se planea un soporte válido, el elemento imposible se salta sin cargo ni objetos caídos y el resto del pedido continúa.

Para pedidos nuevos, Inmuebles registra los pistones que instala de verdad y aplaza su movimiento hasta terminar o cancelar la construcción. Así puede colocarse el agua de fuente antes de que un pistón nuevo empuje magma o arena de almas a su columna. No se desactivan pistones preexistentes o ajenos y los mecanismos aplazados vuelven a comprobarse mediante actualizaciones normales de potencia de Minecraft al cargar los chunks circundantes. Los pedidos antiguos aceptados conservan su plan y comportamiento originales.

[Encargar un edificio](realty.md) · [Índice de la guía](index.md)
