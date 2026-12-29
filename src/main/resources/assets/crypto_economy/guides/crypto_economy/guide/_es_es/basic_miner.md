---
navigation:
  parent: "category-mining.md"
  title: "Equipo de minería básico"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Equipo de minería básico

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Empieza con una GPU funcional. Añadir tarjetas aumenta tanto la tasa de hash del equipo como la energía que necesita por tick.

Las tolvas y tuberías de objetos compatibles pueden insertar GPU funcionales por cualquier lado, incluso con el equipo encendido. Apaga el equipo para extraer una GPU.

## Primer arranque

1. Suministra FE al equipo y coloca una GPU funcional en una ranura de cálculo.
2. Elige moneda y comprueba el destinatario del pago antes de activar la máquina.
3. Comprueba producción y energía juntas. Si el equipo se sigue deteniendo, comprueba el suministro FE y el modo de redstone.

## Dos ejemplos sin modificaciones

| GPU instaladas | MH/s | FE/t totales |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1458 | 4520 |

## Dimensionar la conexión eléctrica

Estos totales ya incluyen el consumo del chasis de 20 FE/t. La reserva predeterminada de 35 000 FE almacena energía; no es la cantidad que produce o necesita el equipo por tick.

## Producción minera nominal por hora

Una moneda a la vez, alimentación continua, ajustes por defecto, sin mejoras y 20 ticks por segundo. Estos ejemplos muestran monedas virtuales, no USDT ni pagos garantizados.

| Configuración | BTC / hora | ETH / hora |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Minería netherita:** el equipo básico apto del propietario original admite hasta 96 tarjetas de Velocidad con ajustes predeterminados en lugar de 64; las tarjetas 65–80 añaden 5 puntos porcentuales cada una a la energía base (naranja) y las 81–96 añaden 10 cada una (rojo). La reserva predeterminada no cambia con los logros. Consulta [Logros](achievements.md).

## Lecturas relacionadas

- [Tarjetas gráficas](gpu.md)
- [Pagos mineros](payouts.md)

[Minería y pagos](category-mining.md)
