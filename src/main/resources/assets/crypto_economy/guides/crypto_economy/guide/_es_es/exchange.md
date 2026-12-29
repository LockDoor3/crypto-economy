---
navigation:
  parent: "category-exchange.md"
  title: "Cartera sencilla: comprar y vender monedas"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Cartera sencilla: comprar y vender monedas

<ItemImage id="minecraft:gold_ingot" scale="2" />

El saldo USDT se muestra completo con separadores de cifras por debajo de 10 cuatrillones de USDT (10^25); a partir de ese umbral se puede abreviar. Es solo formato visual.

## Tu primera operación al contado

1. Abre el portátil y elige **Cartera**. Pulsa **Comprar** y selecciona cualquier moneda disponible para comprar. Seleccionar una fila de moneda en la cartera abre su gráfico; no hace una orden.

2. Introduce el importe a gastar en USDT de juego o cuánto quieres comprar de la moneda seleccionada. El otro campo se actualiza a la cotización actual. Comprueba ambos números, después pulsa **Comprar**.

3. Para vender, vuelve a **Cartera → Vender** y elige la moneda. Introduce cuánto vender y comprueba el total USDT antes de pulsar **Vender**. Solo se puede vender el saldo libre. Encuentra tus operaciones en **Historial → Al contado**.


## Leer la cartera

**Cartera total** incluye USDT de juego y activos que se pueden valorar. Si falta una cotización, el activo queda fuera del subtotal hasta recuperar su precio; las monedas no han desaparecido. El total siempre se muestra completo con separadores de cifras, nunca con unidad abreviada. El cambio de una hora es una cifra aparte. Un guion indica que no hay una comparación adecuada.

Las monedas fijadas se quedan arriba en la cartera y en la lista de Comprar. Vender solo muestra monedas con saldo libre positivo, aunque una moneda oculta esté fijada. Abre una moneda para consultar su gráfico (día, semana, mes o año) o fijarla. **Enviar** abre una transferencia a otro jugador, no una venta.


Haz clic en el icono de moneda o el texto del precio en la cabecera de su gráfico en modo sencillo para abrir el mismo cuadro de información de moneda que usa el botón Info avanzado. Esto no inicia una operación ni cambia la fijación.

## Cambiar de vista

Elige **Ajustes → Vista avanzada** para órdenes limitadas y futuros. Ambas vistas usan la misma cartera e historial de juego. Las compras al contado no usan apalancamiento.

La interfaz recuerda navegación, periodos del gráfico y controles de órdenes. Los importes introducidos y las transacciones no enviadas no se reanudan automáticamente.


## Recompensa del logro de Mercado

El logro Mercado netherita elimina la comisión de las transferencias entre jugadores del propietario y eleva su límite personal de futuros de 125× a 150×. Las transferencias normales aplican una comisión del 2% (redondeada hacia abajo a la precisión del activo); la recompensa no cambia los precios de operaciones ni las comisiones de otros jugadores. Consulta [Logros](achievements.md).

Live Crypto está activado por defecto en el servidor. Una breve interrupción del transporte conserva precios ya confirmados durante, como máximo, la ventana de vigencia configurada (10 segundos por defecto, incluido el límite). Los pares al contado con poca actividad pueden reconfirmarse mediante una nueva observación oficial con el mismo ID y precio de última operación. Los futuros conservan el precio real de última operación con una instantánea verificada del proveedor y todavía requieren un precio de marca actualizado de forma independiente. Se conserva la hora original de transacción. Una respuesta fallida, antigua o contradictoria no puede renovar una confirmación. Pares pausados y confirmaciones caducadas no pueden autorizar órdenes; los últimos precios aceptados o los de referencia incluidos son entonces solo de visualización. Un mundo nuevo sin red usa los precios de referencia incluidos hasta que se recuperan los datos en vivo. Tras dos confirmaciones nuevas del feed al contado, se comprueban las órdenes en vivo pendientes aunque el precio no haya cambiado. Las respuestas retrasadas no pueden sobrescribir precios aceptados más recientes. Un administrador puede desactivar Live Crypto expresamente para compras y ventas ordinarias al contado a precio fijo; las órdenes avanzadas al contado y Futuros siguen sin estar disponibles.

El mod solicita metadatos al contado solo para sus 20 monedas compatibles, comprime las respuestas de mercado y limita la espera de red. Un agotamiento de tiempo de transporte o una conexión reiniciada puede cambiar una vez a otro host oficial de Binance Spot; las restricciones del proveedor, los límites de petición, las respuestas no válidas y las peticiones canceladas nunca provocan ese cambio. Los cambios satisfactorios conservan la fuente oficial de precios durante la sesión actual.

Durante una congelación temporal de conexión, el historial de velas ya cargado permanece visible en la misma cartera abierta. Se conservan moneda, mercado, intervalo y desplazamiento de historial seleccionados. No se inventan velas nuevas; la carga de más historial se reanuda tras recuperar la conexión. Desactivar Live Crypto expresamente conserva el comportamiento existente de precios estáticos.

## Lecturas relacionadas

- [Al contado: intercambiar monedas a mercado o con límite](exchange_spot.md)
- [Futuros: abrir y cerrar una posición](exchange_futures.md)
- [Cartera: fondos libres, reservas y posiciones](exchange_portfolio.md)
- [Historial: buscar una transacción](exchange_history.md)
- [Pagos mineros](payouts.md)

[Guía de cartera](category-exchange.md)
