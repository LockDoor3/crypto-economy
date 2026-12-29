---
navigation:
  parent: "category-shop.md"
  title: "Investigar, comprar y vender"
  icon: "minecraft:emerald"
  position: 120
---

# Investigar, comprar y vender

<ItemImage id="minecraft:emerald" scale="2" />

Un precio indica cuánto cuesta un objeto. La marca de investigación indica si puedes comprarlo. Son dos comprobaciones distintas.

Si Jade está instalado en el cliente, al mirar un bloque se muestran justo debajo de su nombre el valor de la tienda y tu propio estado de investigación (marca verde o cruz roja). Los bloques sin precio no muestran esa línea. En los ajustes del cliente puedes activar o desactivar los precios de bloques en Jade sin cambiar los precios fuera de la tienda.

El saldo USDT se muestra completo con separadores de cifras hasta un billón de USDT (10^12) incluido; solo se abrevia por encima del umbral. Es solo formato visual.

## De la búsqueda a la compra

1. Encuentra el objeto por nombre o categoría. Comprueba precio unitario y marca de investigación.
2. Si está bloqueado, abre sus condiciones de investigación. Los objetos normales pueden aceptar una pila completa o un objeto más una comisión. Los equipos especiales pueden tener coste y requisito propios.
3. Una vez desbloqueado, elige cantidad y comprueba el total antes de pagar.

Pon cualquier objeto del cursor en una ranura antes de iniciar una compra, investigación o venta en la tienda. Puedes seguir moviendo objetos entre ranuras como de costumbre.

Un clic normal en una tarjeta de objeto investigado compra **un objeto en tu inventario principal**, no en el cursor. Mayús-clic compra hasta una pila, limitado por fondos, espacio y lotes enteros con precio. Para elegir una cantidad, Ctrl-clic en la tarjeta; úsalo cuando un objeto no se pueda valorar en céntimos enteros.

## ¿Por qué este precio?

La valoración por recetas compara el coste de los ingredientes por objeto producido, no solo por fabricación. Gana la ruta válida más barata, salvo que se aplique un precio fijo o una sustitución de precio del mundo.

Si el precio unitario derivado es inferior a un céntimo, no se lista ninguna oferta o investigación automática para ese resultado. Un precio fijo explícito o una sustitución de precio del mundo puede definir una oferta igualmente. La tienda recuerda categoría, orden y filtro de solo investigados.

## Vender sin confundir los atajos

Coloca un objeto investigado apto en la ranura de venta para venderlo manualmente. Mayús + clic izquierdo sobre una pila vendible del inventario es un atajo de venta, no una forma de moverla a un almacén.

**¿Qué puedo vender?** La ranura de venta manual, venta rápida y venta automática requieren un objeto intacto. Una GPU o módulo minero también debe tener durabilidad interna completa. Por ejemplo, una espada encantada apta con durabilidad completa se vende exactamente al precio de catálogo de la espada: los encantamientos no añaden un extra. El objeto debe tener ya un precio y los demás datos como nombre personalizado o contenido almacenado deben coincidir con la muestra de catálogo. La investigación usa sus reglas existentes.

## Si una venta está esperando

Si una venta superaría el límite de saldo USDT virtual, los objetos quedan reservados hasta que quepa el pago completo; la tienda no los retira otra vez. Una venta interrumpida que no se puede verificar queda suspendida. Las siguientes operaciones en la tienda de ese jugador esperan a la venta pendiente; otros jugadores y aplicaciones no están bloqueados.

## Restablecer investigaciones

Un jugador con trucos activados en partida individual o permiso de operador nivel 2 o superior en servidor puede modificar su propia investigación. `/crypto_economy shop unlearn minecraft:stone` olvida la piedra; `/crypto_economy shop unlearn *` borra toda **tu** investigación de tienda. Ningún comando vende objetos ni emite un reembolso. Los demás jugadores conservan su investigación.


## Logro de Tienda y visibilidad

El filtro Sin investigar también muestra objetos sin precio. En JEI, Ocultar grupo junto a Añadir marcador es reversible y conserva los objetos ocultados manualmente. Desactivar Minería retira las GPU, módulos, equipos, servidores mineros y mejoras relacionadas de la tienda; el historial de investigación permanece. Con Tienda netherita, la investigación ordinaria de pila de 64 requiere 16 objetos y el recargo para individuales es de uno en vez de cuatro equivalentes de objeto. La investigación especial y precios de compra/venta permanecen iguales. Consulta [Logros](achievements.md).

El ghast seco no tiene precio intencionadamente en Minecraft 26.3; su receta no vuelve a añadir un precio de tienda.

Los cohetes de fuegos artificiales normales con Vuelo 1, 2 y 3 tienen precios distintos basados en los ingredientes reales de la receta; comparten investigación. No se comercia con cohetes con efectos de explosión o datos personalizados no coincidentes.

Abre el Historial para ver las operaciones confirmadas de la tienda. Todas reúne compras y ventas; se conservan hasta 100 grupos por dirección. Las operaciones con el mismo ID de objeto y dirección durante los 60 segundos fijos desde la primera operación se agrupan con cantidades e importes totales exactos. Los pagos siguen siendo inmediatos. Los datos antiguos o no disponibles pueden dejar incompleto el historial.

## Lecturas relacionadas

- [Interfaces de mercado](market.md)

[Tienda y automatización](category-shop.md)
