---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko liquida una caída según la casilla inferior donde termina la ficha. La etiqueta de una casilla muestra su factor de pago.

## Soltar una ficha

1. Fija la apuesta virtual, el número de filas y el nivel de riesgo. Comprueba los factores indicados en las casillas inferiores para esa configuración.
2. Inicia la caída. El recorrido de la ficha es una animación; la casilla final liquida la ronda.
3. Compara el resultado mostrado con la apuesta y comprueba la ronda liquidada en Historial.

## Leer el pago de una casilla

Para una ficha, un factor inferior a 1 devuelve menos que su apuesta, 1 devuelve la apuesta y más de 1 devuelve más. La opción de 100 bolas lanza un lote y cobra la apuesta de 99 bolas.

Las fichas individuales mantienen el intervalo existente de 200 ms, con hasta 30 fichas individuales en vuelo. El tiempo de espera compartido de Juegos de azar configurado solo empieza tras liquidarse la última ficha de la serie; no interrumpe una serie activa.

## Lecturas relacionadas

[Cómo funcionan los juegos](games.md)

[Juegos](category-games.md)
