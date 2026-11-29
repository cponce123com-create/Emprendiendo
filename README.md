# Emprendiendo

Base de aplicación Android nativa para administrar fiados, inventario y producción. Fase 0: estructura inicial; no es una aplicación comercial funcional.

## Componentes
- `android/`: Kotlin y Jetpack Compose.
- `backend/`: API TypeScript y Prisma para PostgreSQL (Neon).
- `docs/`: arquitectura y siguientes pasos.

La API de ejemplo expone únicamente `/health`. No se han implementado cuentas, deudas, sincronización, fotos ni despliegue. Nunca guardar credenciales en el repositorio.

### Android
Abrir `android/` con Android Studio; requiere JDK 17 y Android SDK 35. Sin Gradle Wrapper incluido inicialmente; Android Studio debe sincronizar con una instalación compatible de Gradle 8.10.2.

### Servidor
Con Node 20 o superior: `cd backend`, `npm install`, `cp .env.example .env`, `npm run prisma:generate`, `npm run build`, `npm start`. Configure DATABASE_URL solo en su entorno. Para validar el esquema: `npx prisma validate`.
