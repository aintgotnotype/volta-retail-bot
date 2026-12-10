# VOLTA — Kit de diseño

Abre `index.html` directamente en un navegador. No requiere instalación, compilación, fuentes externas ni conexión a Internet. `brand.html` muestra los recursos de identidad y permite abrir cada SVG.

## Archivos
- `index.html`: maqueta adaptable de la tienda, con navegación por anclas.
- `styles.css`: estilos, colores y adaptación a pantallas de 700 px o menos.
- `brand.html`: catálogo visual de marca.
- `assets/referencia-original.png`: imagen aprobada completa, sin modificaciones.
- `assets/logo-*.svg`: logotipos vectoriales reconstruidos con trazados.
- `assets/simbolo-*.svg`: V eléctrica negra, amarilla y blanca.
- `assets/favicon.svg`: icono de pestaña.
- `assets/icons/`: buscar, favoritos, bolsa, perfil, menú, flecha y cerrar.
- `DESIGN.md`: reglas de diseño, alcance y guía de integración.
- `PROMPT.md`: especificación para regenerar la dirección visual.

La página es una maqueta visual: no procesa compras ni tiene inventario, precios, usuarios o conexión con API. Los enlaces presentes llevan a secciones o archivos reales. Los iconos de bolsa, favoritos y perfil se entregan como recursos, sin simular funciones comerciales inexistentes.

La fotografía se presenta mediante ventanas CSS sobre la referencia original. Esto mantiene el material aprobado sin editar el PNG. Para producción, sustituye estas ventanas por fotografías individuales de producto y campaña en alta resolución. Los SVG son una reconstrucción editable aproximada del concepto, no una extracción exacta de sus letras.

## Proyecto Spring Boot
Este kit se entrega en una carpeta independiente para revisión. Para servirlo desde el proyecto, copia el contenido del kit a `src/main/resources/static/volta/`. Al arrancar la aplicación con su configuración habitual, abre `/volta/index.html` en la misma dirección base de la aplicación. Revisa antes las reglas de seguridad y rutas del proyecto. No se cambiaron archivos Java, configuración, dependencias ni credenciales.
