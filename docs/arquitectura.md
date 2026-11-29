# Arquitectura inicial

Android en Kotlin, Compose, almacenamiento local y sincronización futura. API TypeScript en Render, acceso a PostgreSQL Neon mediante Prisma y fotografías privadas en Cloudinary. Los componentes externos no están configurados.

La API debe verificar membresía y rol en cada operación: dueña administra; vendedora registra créditos y pagos. Las correcciones deben quedar auditadas. Nunca poner secretos en Android ni publicar fotografías de clientes.

La venta al contado es una estimación por producto: inventario inicial + entradas - inventario final - fiados - mermas - regalos. Pagos de deudas anteriores se muestran aparte. La sincronización requiere operaciones idempotentes, manejo de conflictos y protección de saldo.

Pendiente: esquema completo de movimientos, pagos y recetas, migraciones, autenticación, pruebas, integración de fotos, sincronización y despliegue. Los planes gratuitos tienen límites que deben revisarse al desplegar.
