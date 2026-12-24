# Drive Music

Aplicación web personal para descubrir y reproducir música y videos motivacionales (autos, música para concentrarse/manejar y autosuperación) usando YouTube oficial y un recomendador propio en Java.

## Stack
- **Frontend:** React + Vite + CSS/JS moderno (YouTube IFrame Player API)
- **Backend:** Java 21 + Spring Boot 4.1 + `RestClient` + Bean Validation

## Cómo ejecutar en local (Etapa 1)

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
