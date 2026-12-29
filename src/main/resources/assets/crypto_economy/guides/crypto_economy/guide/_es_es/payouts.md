---
navigation:
  parent: "category-mining.md"
  title: "Pagos mineros"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Pagos mineros

<ItemImage id="minecraft:gold_nugget" scale="2" />

Un minero produce una moneda seleccionada para el destinatario elegido. La moneda minada no se vende automáticamente por USDT.

Cada minero copiado recibe su propia identidad de minería. El trabajo sin pagar copiado no se cuenta otra vez; se conservan hardware, desgaste y ajustes. Un traslado normal de bloque conserva el periodo original sin terminar cuando coincide con el registro del servidor.

## Leer la pantalla de pagos

| Importe | Significado |
| --- | --- |
| Producido | Total de moneda generada |
| Pagado | Ya acreditado al destinatario |
| Producido − pagado | Importe aún pendiente de acreditar |

## Cuando el saldo no cambia

1. En la máquina, comprueba moneda y destinatario seleccionados. En el portátil, consulta esa misma moneda en Pagos mineros.
2. Deja pasar una ventana completa de minería: 1200 ticks de juego en marcha son aproximadamente un minuto a 20 TPS. Un mundo pausado o lento tarda más en tiempo real.
3. Compara producido y pagado; después comprueba el saldo de moneda, no el saldo USDT. Para obtener USDT, vende la moneda al contado.

Si **Producido** supera a **Pagado**, algunas monedas aún pueden pertenecer a una ventana de minería abierta. Si falla el crédito de una ventana completada, el minero pone en cola el pago para otro intento tras 600 ticks del mundo (unos 30 segundos a 20 TPS). Comprueba el [historial de transacciones](exchange_history.md) del mismo destinatario en vez de contar una cantidad en cola como gastable.

## Ajustes de minería del servidor

En **Ajustes del servidor → Minería**, el multiplicador de pago es 1× por defecto y puede oscilar entre 0,1× y 100×. Afecta a nuevas monedas acumuladas de todos los mineros, no al consumo, desgaste, mejoras de velocidad o eficiencia, ni a producción ya acumulada. Desactivar la minería detiene acumulación, consumo de FE y desgaste y bloquea nuevas operaciones e investigaciones de equipos mineros. Al volver a activarla se conservan los componentes instalados, investigaciones previas y créditos pendientes.

## Ejemplo: una moneda, una hora

Con ajustes predeterminados y suministro continuo, una RTX 2060 Super a 32 MH/s tiene una producción nominal de 0,01 BTC por hora. El ASIC a 96 MH/s tiene tres veces la producción nominal: 0,03 BTC. La producción real varía.


## Logro de minería

Solo los pagos confirmados hacen avanzar los logros de minería. El valor USDT se fija con el precio al momento del pago; los cambios posteriores del mercado no lo revalorizan. No se asigna un valor USDT supuesto a pagos antiguos cuya cotización no se registró. Consulta [Logros](achievements.md).

## Lecturas relacionadas

- [Mercado de criptomonedas](exchange.md)

[Minería y pagos](category-mining.md)
