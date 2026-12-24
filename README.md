# Drive Music

Aplicación web personal para descubrir y reproducir música y videos motivacionales (autos, música para concentrarse/manejar y autosuperación) usando YouTube oficial y un recomendador propio en Java.

## Qué incluye
- **Frontend:** React 19 + Vite, reproductor oficial YouTube IFrame API, layout Bento con Ambient Glow, radar de gustos, modo enfoque, favoritos, filtro en vivo y atajos de teclado (`L`, `N`, `F`).
- **Backend:** Java 21 + Spring Boot 4.1 + Spring Data JPA (H2 en archivo local / PostgreSQL en producción) + Spring Security OAuth 2.0 (Google).
- **Descubrimiento:** lee feeds RSS oficiales de YouTube sin API Key y soporta búsqueda abierta con **YouTube Data API v3** al configurar `YOUTUBE_API_KEY`.

## Cómo ejecutar en local
### 1. Backend (puerto 8080)
```powershell
cd backend
& "C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd" spring-boot:run
```

### 2. Frontend (puerto 5173)
```powershell
cd frontend
cmd /c npm install
cmd /c npm run dev
```

Abrir `http://localhost:5173`.

## Cómo publicar gratis en la nube
1. **Base de datos (PostgreSQL gratis):** creá un proyecto en **Neon** y copiá su URL JDBC (`DATABASE_URL`, `DB_USER`, `DB_PASSWORD`).
2. **Backend (Render o Koyeb gratis):** conectá este repo apuntando al root `backend/` (usa `backend/Dockerfile`) y cargá las variables de `.env.example` (`DATABASE_URL`, `DB_USER`, `DB_PASSWORD`, `FRONTEND_URL`, y opcionalmente `YOUTUBE_API_KEY`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`).
3. **Frontend (Vercel gratis):** importá la carpeta `frontend/` y definí `VITE_API_URL` con la URL pública de tu backend.
4. **Google OAuth 2.0 y YouTube API:** en Google Cloud Console habilitá *YouTube Data API v3* (API Key) y creá credenciales OAuth 2.0 Web con redirect URI `<URL_BACKEND>/login/oauth2/code/google`.
