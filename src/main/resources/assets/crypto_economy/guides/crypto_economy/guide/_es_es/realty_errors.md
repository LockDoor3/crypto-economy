---
navigation:
  parent: "category-realty.md"
  title: "Errores de construcción"
  icon: "minecraft:barrier"
  position: 40
---

# Errores de construcción

<ItemImage id="minecraft:barrier" scale="2" />

**Archivo ausente o ilegible:** abre la carpeta de esquemas de la instancia actual, descomprime el archivo, comprueba formato y actualiza. Se puede rechazar un archivo o esquema demasiado grande durante la lectura.

**Lugar bloqueado:** mueve la vista previa a terreno generado y cargado dentro del radio permitido y el límite del mundo. Apártate si la vista previa coincide con el jugador. El mod comprueba posiciones ocupadas, bloques protegidos y almacenamiento antes de construir.

**Materiales o fondos:** los materiales de tienda sin investigar aparecen como faltantes, pero no impiden hacer un pedido. Investígalos para continuar sus colocaciones. Para bloques aptos sin precio, suministra el objeto coincidente u oculta el material. Si ha cambiado la estimación, vuelve a abrirla o actualízala y comprueba el nuevo total antes de confirmar. Otro trabajo activo también puede bloquear uno nuevo.

**Límites de tamaño:** por defecto son 5 000 000 cambios de bloque, 10 000 000 celdas del lugar inspeccionadas y 5 000 000 celdas importadas incluido aire. Los ajustes del servidor permiten aumentarlos a 250 000 000 / 500 000 000 / 50 000 000. El archivo comprimido y el NBT decodificado tienen por defecto 16 / 256 MiB y se pueden aumentar a 1024 / 16 384 MiB. Los límites efectivos dependen del heap de JVM. El alcance de colocación desde el punto de compra sigue siendo de 500 bloques como máximo.

**Construcción en espera:** comprueba **Mis construcciones** para ver pausa manual, presencia del jugador y chunks cargados. Pulsa **Esperando materiales**, o abre **Materiales que faltan** desde el pedido activo. Usa **Tomar del inventario** con objetos normales coincidentes para cubrir la cantidad reservada / necesaria, o continúa expresamente sin la cantidad que falta. Llevar los objetos encima no repone la reserva y el mod no los compra automáticamente.

**Bloqueada o esperando existencias:** un bloque imprevisto pausa el pedido activo sin reembolsar ni consumir esa colocación. Restaura el lugar confirmado para reanudar, o cancela expresamente. El propietario del pedido recibe un aviso privado en el chat del juego, no un anuncio general. La finalización exitosa sigue mostrando nombre y coste del edificio con su sonido, sin mensaje de finalización en el chat.

**Recuperación requerida:** si un registro de material o colocación restaurado no puede verificarse, el pedido conserva su lugar en la única ranura de construcción activa del mundo. No sigue colocando bloques ni emite un reembolso automático. No es una pausa manual: no hagas un segundo pedido ni borres el primero. Conserva la copia de seguridad del mundo para el administrador.

**Desactivado en el servidor:** el botón no disponible de Inmuebles refleja el ajuste del servidor, no un problema de saldo. Un operador puede comprobar `/crypto_economy settings realty`; añade `on` o `off` para cambiarlo. Desactivar acceso no cancela pedidos aceptados. Con JAR de cliente y servidor coincidentes, activar Inmuebles permite importación local de esquemas mediante geometría canónica limitada; los permisos y límites del servidor siguen aplicándose.

## Leer el aviso de pausa

El aviso de chat privado identifica la causa real más precisamente que el estado general «bloque en medio». Una entidad viva que bloquea incluye su nombre/tipo, coordenadas reales y coordenadas del bloque previsto; aparta la entidad. Un aviso de soporte faltante identifica el elemento acoplado y la posición de soporte requerida. Si el soporte es otra colocación prevista, la construcción ordena primero las dependencias sin pagar sin cambiar el prefijo pagado existente. Si el soporte falta tras completar su colocación, restáuralo si el plan lo permite en vez de romper bloques ajenos. Un soporte cíclico o sin investigar sigue pausado sin nuevos cargos. El agua/lava en movimiento no necesita despeje; las fuentes reales, contenidos protegidos y celdas confirmadas cambiadas siguen protegidos. Haz una copia de seguridad del mundo antes de reemplazar una compilación del mod: un pedido activo puede registrar un nuevo punto de control de orden de dependencias y una compilación anterior quizá no lo entienda. El mensaje tiene frecuencia limitada; un trabajo pausado conserva su punto de control y fondos reservados. Nunca fuerces la retirada de bloques ni descartes el punto de control para eludir la verificación.

Si una colocación de fuente de agua en un pedido antiguo está bloqueada por magma o arena de almas junto a un pistón pegajoso, el mecanismo puede haber movido su propio bloque a la futura columna de agua. No retires el bloque a ciegas: podría ser una pieza pagada del ascensor. Los pedidos nuevos aplazan sus pistones recién instalados; no alteran retroactivamente un pedido antiguo aceptado. Un diario de colocación de pistones no verificable pausa el pedido nuevo en vez de adivinar la propiedad del bloque.

[Encargar un edificio](realty.md) · [Índice de la guía](index.md)
