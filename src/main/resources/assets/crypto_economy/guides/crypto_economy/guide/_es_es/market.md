---
navigation:
  parent: "category-shop.md"
  title: "Interfaces de mercado"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Interfaces de mercado

Con Jade opcional instalado, apuntar a una interfaz de mercado, interfaz ME, equipo de minería básico, minero ASIC o cualquiera de las mitades de un servidor minero con propietario muestra el propietario real del bloque en verde. No es el destinatario del pago minero. El mod también funciona sin Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Una interfaz de mercado compra existencias para su propietario y vende mercancías aptas de entrada. La muestra indica qué comprar; la muestra en sí no es mercancía de venta.

**Tanto la interfaz de mercado normal como la avanzada solo pueden comprar y vender un objeto después de que el propietario del bloque lo haya investigado en la tienda. Si no está investigado, ni la compra ni la venta funcionarán.**

Ambas interfaces usan las reglas de venta de la tienda: solo mercancía intacta, incluida la durabilidad interna completa de GPU y módulos mineros. Un objeto encantado apto rinde su precio base de catálogo, no un extra. Los objetos sin precio y los datos o contenidos personalizados que no coincidan siguen excluidos; las muestras de compra y la investigación no cambian.

## ¿Quién posee el bloque?

El jugador que coloca cualquiera de las interfaces es su propietario. Comprueba la investigación de tienda de ese jugador, abona ventas a su cartera y financia compras desde ella. Solo el propietario puede cambiar la muestra o los ajustes. Empezar a picar el bloque muestra el nombre del propietario encima de la barra de acceso rápido.

Otro jugador no puede picar tu interfaz a mano ni con una herramienta. Como propietario, usa un pico para picarla más rápido; también funciona a mano desnuda. La interfaz avanzada tiene la dureza de la piedra. Si una operación sigue pendiente, espera a que termine antes de romper el bloque.

El objeto de interfaz caído muestra en verde el propietario anterior. Volver a colocarlo asigna al nuevo jugador que lo coloca como propietario; ese nombre decorativo no transfiere la cartera antigua ni los ajustes.

## Elegir una interfaz

| Bloque | Entrada / salida | Objetivo de existencias hasta |
| --- | --- | --- |
| Normal | 1 / 1 | 64 |
| Avanzada | 9 / 9 | 576 |
| ME | Catálogo de solo lectura / extracción | Cantidad que puedes comprar actualmente |

## Configurar la reposición

1. Coloca el objeto deseado en la ranura de muestra. Ajusta un objetivo de existencias adecuado para la salida y el presupuesto.
2. Comprueba Comprar tras elegir o sustituir una muestra. Actívalo cuando estés listo para que el bloque gaste USDT. Vender controla por separado la mercancía de entrada.
3. Si la reposición se detiene, comprueba investigación, saldo, espacio de salida y existencias actuales respecto al objetivo.

Si el bloque no puede conciliar una compra o venta restauradas con el recibo de la cartera, suspende esa operación. No entrega otra compra ni devuelve mercancías de venta por suposición. Pide al administrador que compruebe el bloque; romperlo no es un paso de recuperación.

## Repetir una configuración

Una tarjeta de configuración copia muestra, objetivo e interruptores. No duplica objetos en la salida o dinero en la cartera.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Interfaz de mercado ME

Las compras empiezan desactivadas en cada nueva colocación. Como propietario, haz clic derecho en el bloque con ambas manos vacías para activar o desactivar las compras. Mientras estén desactivadas, no se muestran existencias disponibles ni se aceptan nuevas compras. El interruptor se guarda con el bloque colocado pero no se transfiere al siguiente propietario mediante el objeto caído. Las redes de almacenamiento y tuberías no proporcionan identidad de jugador a la interfaz general de objetos: protege el bloque activado y la red conectada contra accesos no autorizados, porque la automatización conectada gasta la cartera de quien lo colocó.

Una transacción normal cancelada solo puede eliminar su propio último registro de reserva no confirmado y comprobado si no le sigue nada; no elimina compras, transacciones históricas ni reservas inciertas. Las cancelaciones intercaladas conservan sus registros persistentes de liberación. Una barrera de seguridad de 250 000 cancelaciones no terminales conservadas pausa las nuevas reservas genéricas, no AE2 ni las operaciones de cartera ajenas; las reservas existentes aún se pueden liquidar. Los límites de escritura por tick protegen la capacidad de respuesta del servidor; las peticiones directas AE2 extraen como máximo la cantidad representable en una sola operación, aunque se muestre una cantidad mayor en el catálogo. Si hace falta recuperación, pide a un operador autorizado que compruebe los registros en vez de editar el diario.

La interfaz de mercado ME es un catálogo virtual de tienda de solo extracción. Conecta un bus de almacenamiento ME de AE2 u otro sistema compatible de automatización de objetos en cualquier cara. En AE2, usa un bus de almacenamiento por catálogo virtual del propietario en una red: varios montajes pueden sumar las mismas cantidades disponibles, pero no gastar dos veces la cartera compartida. AE2 es opcional; la capacidad normal de objetos de NeoForge está disponible sin él. La vista previa de objetos de Jade puede leer esa capacidad sin comprar nada.

Solo se ofrecen objetos actualmente aptos e investigados por el jugador que colocó el bloque. La cantidad mostrada es lo que se puede comprar con los USDT disponibles del propietario al precio actual de la tienda; todos los objetos e interfaces comparten cartera, así que esas cantidades separadas no pueden comprarse todas a la vez. Los lotes indivisibles de fracciones de céntimo solo se venden como lotes enteros, sin redondear precios. Inserciones y ventas se rechazan. No hay un inventario físico o saldo independiente que duplicar.

Las consultas simuladas de AE2 no realizan compras. Otros clientes transaccionales de objetos reservan el precio exacto antes de una extracción provisional; un aborto normal lo libera y solo una extracción confirmada se convierte en compra. El servidor limita peticiones reales y provisionales por tick para proteger el rendimiento. Ante una interrupción, nunca se deduce una transferencia incierta no pagada o no entregada a partir del almacenamiento ajeno: una reserva persistente sin resolver queda retenida para que un operador la resuelva. Ningún mod puede garantizar que otro mod de almacenamiento haya guardado de forma independiente un objeto transferido tras un fallo. Un administrador puede inspeccionar reservas en disputa con `/crypto_economy me_market recovery list` y resolver un resultado comprobado con los comandos capture/release que requieren confirmación.

Solo el propietario puede romper el bloque a mano; la automatización usa su cartera. Un bloque caído muestra al propietario anterior en verde, igual que las interfaces normal y avanzada; el nuevo jugador que lo coloca se convierte en propietario. El bloque nuevo se puede desactivar independientemente en la configuración del servidor.

Fabrica una interfaz de mercado ME con cuatro interfaces de mercado avanzadas (esquinas), tres lingotes de netherita, una estrella del Nether (centro) y una placa base del portátil (centro inferior). Si la piedra está investigada y cuesta 0,01 USDT, un saldo de 0,64 USDT muestra 64 bloques de piedra. Todo objeto apto sigue la misma regla.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Lecturas relacionadas

- [Investigar, comprar y vender](shop.md)
- [Tarjeta de configuración](config_card.md)

[Tienda y automatización](category-shop.md)
