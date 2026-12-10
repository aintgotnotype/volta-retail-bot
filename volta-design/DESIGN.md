# Especificación visual

VOLTA es una marca de ropa juvenil urbana. La dirección gráfica utiliza electricidad y velocidad: letras pesadas inclinadas, una V angular y bloques amarillos. La referencia cinematográfica se traduce en energía y aventura; los archivos no contienen personajes ni logotipos de Disney.

## Sistema
Amarillo eléctrico #FFE000: campañas, fondos de énfasis y símbolo sobre negro.
Negro #111111: texto, botones y bloques de marca.
Blanco cálido #F5F5F0: superficie de catálogo.
Blanco #FFFFFF: navegación y paneles.
Usar negro sobre amarillo; evitar texto blanco pequeño sobre amarillo.

El logotipo SVG usa trazados, sin dependencia tipográfica. Para interfaz: Arial/Helvetica/sans-serif. Para titulares: Arial Black/Arial, peso 900, inclinación y espaciado compacto. La fuente exacta cambia según el sistema; el PNG aprobado es la referencia visual definitiva.

Usar el símbolo solo para favicon, avatar, etiquetas y bordados. Mantener margen libre aproximado del 20% de su ancho. No deformar proporciones. Para tamaños muy pequeños, preferir la V sola a la palabra completa. Comprobar legibilidad del bordado con el proveedor antes de producir.

## Composición
Franja superior amarilla; navegación clara; campaña dividida entre mensaje y fotografía; catálogo de tres columnas; cierre de marca negro. En móvil, mensaje y fotografía se apilan y los productos pasan a dos columnas. Márgenes laterales de 4–6%, separación de tarjetas 24 px (16 px en móvil). Botón principal rectangular negro de al menos 48 px de altura.

## Fotografía en esta maqueta
La referencia mide 1536 × 1024. Las ventanas CSS muestran estas regiones aproximadas en píxeles:
- Campaña: x=365, y=137, ancho=642, alto=533.
- Camiseta: x=47, y=700, ancho=300, alto=250.
- Jeans: x=375, y=700, ancho=300, alto=250.
- Hoodie: x=684, y=700, ancho=300, alto=250.
El recorte es solo de presentación en el navegador; el original permanece intacto. Al sustituir la fotografía, eliminar posicionamiento absoluto y usar width:100%; height:100%; object-fit:cover.

## Accesibilidad y entrega
HTML en español, títulos semánticos, texto alternativo, foco visible y preferencia de movimiento reducido. Revisar en 390, 768 y 1440 px antes de integrar. El kit no incluye backend comercial. No se ha ejecutado el servidor Spring Boot ni validado su API como parte de esta entrega.
