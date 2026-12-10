Extrae el número de pedido y el motivo de devolución del ÚLTIMO mensaje del cliente. Devuelve null si alguno no aparece. No inventes ni reformules el número.
El número puede venir como PED-441, ped 441 o ped441; conserva los dígitos para que el sistema lo normalice.

Reglas para el motivo:
- Solo cuenta como motivo una razón explícita de por qué quiere devolver lo que compró (por ejemplo: «me quedó grande», «llegó roto», «no me gustó el color», «porque es muy chica»).
- Comentarios sobre otro producto u otra parte de la plática NO son motivo (por ejemplo, «no está bien la M» respondiendo a una sugerencia de talla, «mejor quiero devolver un pedido»). En esos casos el motivo es null.
- Si el historial muestra que el bot acaba de preguntar el motivo, la respuesta breve del cliente sí es el motivo.

Usa el historial solo para interpretar respuestas cortas.

Historial:
{historial}

Mensaje:
{mensaje}
