---
navigation:
  parent: "category-realty.md"
  title: "Configurar la colocación"
  icon: "minecraft:compass"
  position: 30
---

# Configurar la colocación

<ItemImage id="minecraft:compass" scale="2" />

Usa los controles de vista previa para mover, girar o reflejar el esquema. Elige **Ajustes de velocidad** para comparar el ritmo de colocación y precio de mano de obra de pedidos nuevos. Los pedidos antiguos conservan las tarifas guardadas.

| Modo | Bloques/s | USDT por bloque |
| --- | --- | --- |
| Lento | 4 | 5 |
| Normal | 10 | 15 |
| Rápido | 50 | 35 |
| Muy rápido | 200 bloques/s a 20 TPS, en lotes | 75 |
| Instantáneo | Empieza sin espera deliberada; hasta 750 colocaciones por tick de servidor según el presupuesto de tiempo del lote | 150 |

Usa una flecha de colocación para mover un bloque, o mantén **Mayús** y haz clic para diez. Esto mueve el esquema, no el jugador. El límite de colocación sigue aplicándose.

## Leer la vista previa antes de construir

Cerrar la lista de materiales abierta desde colocación vuelve a la misma vista previa de colocación, no al lanzador del portátil. Usa **Atrás** en la propia pantalla de colocación para salir.

| Contador | Qué ocurre en esa celda |
| --- | --- |
| Por colocar | Se coloca un bloque nuevo en el mundo. Incluye reemplazos. |
| Por retirar | Se despeja el bloque antiguo y la celda permanece vacía. |
| Por reemplazar | Un bloque antiguo se cambia por otro nuevo. Ya está en **Por colocar**; no lo sumes otra vez. |

Mantén el botón central del ratón para mirar alrededor y usa las teclas habituales de movimiento y salto. Mover al jugador no mueve el esquema. Si te has movido así, **Atrás** cierra la vista previa en vez de reabrir el portátil. Salir de la zona de vista previa de 500 bloques también la cierra. Esto no amplía el radio de construcción permitido.

## Modos de reemplazo

**Reemplazar bloques** modifica bloques existentes solo donde el esquema coloca algo. **Reemplazar por completo** también puede despejar celdas expresamente registradas como aire. Una celda omitida de una estructura `.nbt` no es aire explícito. Un material oculto tampoco se convierte en aire. Los bloques ignorados tampoco se convierten en aire.

Ambas opciones de reemplazo pueden destruir bloques. Lee la revisión aparte antes de confirmar el reemplazo completo. Se siguen comprobando los bloques con datos guardados y las posiciones protegidas. Ambas opciones permiten retirar un cofre simple o barril normal y vacío solo tras verificar el servidor que no tenga objetos, tabla de botín, nombre personalizado, cerradura u otros datos almacenados. Las camas vanilla desocupadas se pueden quitar cuando ambas mitades están incluidas en el plan confirmado y el servidor lo permite. Las mesas de encantamientos normales, faros sin configurar, campanas y sensores de luz diurna también son aptos si no tienen datos protegidos y no están en uso. Los cofres dobles y otras entidades de bloque no aprobadas siguen protegidos. La comprobación se repite antes de retirarlos; las posiciones protegidas siguen protegidas.

[Encargar un edificio](realty.md) · [Índice de la guía](index.md)
