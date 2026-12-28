package com.fredy.drivemusic.service;

import com.fredy.drivemusic.model.Categoria;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Integración opcional y 100% gratuita ($0/mes) con Google Gemini API (Google AI Studio Free Tier).
 * Si GEMINI_API_KEY no está configurada o alcanza el límite diario gratuito (HTTP 429),
 * devuelve lista vacía sin lanzar error para que el sistema haga fallback transparente a Deezer + YouTube.
 */
@Service
public class GeminiCuratorService {

    public record SugerenciaIa(String artista, String cancion, String motivo) {}

    private record CacheEntry(List<SugerenciaIa> sugerencias, Instant expiraEn) {}

    private static final Pattern ITEM_JSON_PATTERN = Pattern.compile(
            "\\{[^{}]*?\"artista\"\\s*:\\s*\"([^\"]+)\"[^{}]*?\"cancion\"\\s*:\\s*\"([^\"]+)\"(?:[^{}]*?\"motivo\"\\s*:\\s*\"([^\"]*)\")?[^{}]*?\\}",
            Pattern.DOTALL
    );

    private static final Duration CACHE_TTL = Duration.ofMinutes(25);

    private final RestClient geminiClient;
    private final String apiKey;
    private final String modeloPrimario;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public GeminiCuratorService(
            @Value("${app.ai.gemini-api-key:}") String apiKey,
            @Value("${app.ai.gemini-model:gemini-2.5-flash}") String modeloPrimario) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modeloPrimario = (modeloPrimario == null || modeloPrimario.isBlank())
                ? "gemini-2.5-flash"
                : modeloPrimario.trim();

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(7));

        this.geminiClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(factory)
                .build();
    }

    public boolean iaActiva() {
        return !apiKey.isEmpty();
    }

    /**
     * Recomienda canciones reales 100% alineadas con la canción que está sonando y los gustos del usuario.
     */
    public List<SugerenciaIa> curarParaCancionActual(
            String artistaActual,
            String tituloActual,
            Categoria estiloObjetivo,
            List<String> artistasFavoritos) {
        if (!iaActiva()) {
            return List.of();
        }

        String artistaBase = (artistaActual == null || artistaActual.isBlank()) ? "Varios" : artistaActual.trim();
        String cacheKey = "rec:" + artistaBase.toLowerCase(Locale.ROOT) + ":" + estiloObjetivo;
        List<SugerenciaIa> enCache = leerCache(cacheKey);
        if (enCache != null) {
            return enCache;
        }

        String favs = (artistasFavoritos == null || artistasFavoritos.isEmpty())
                ? artistaBase
                : String.join(", ", artistasFavoritos.stream().limit(5).toList());

        String prompt = """
                Actuá como curador musical experto.
                El usuario está escuchando "%s" de "%s" (estilo %s) y sus artistas favoritos son: %s.
                Sugerí 6 canciones oficiales reales que mantengan 100%% ese mismo estilo, época o energía:
                - Incluí 2 otros éxitos famosos de "%s" (distintos de "%s").
                - Incluí 4 éxitos de artistas muy afines a "%s" dentro del estilo %s.
                - Prohibido temas navideños, compilados de 1 hora, karaoke o covers.
                Respondé ÚNICAMENTE un arreglo JSON válido con este formato exacto:
                [{"artista":"Nombre","cancion":"Título","motivo":"Breve razón en español (máx 36 caracteres)"}]
                """.formatted(
                limpiarComillas(tituloActual),
                limpiarComillas(artistaBase),
                descripcionEstilo(estiloObjetivo),
                limpiarComillas(favs),
                limpiarComillas(artistaBase),
                limpiarComillas(tituloActual),
                limpiarComillas(artistaBase),
                descripcionEstilo(estiloObjetivo)
        );

        List<SugerenciaIa> resultado = consultarGemini(prompt);
        if (!resultado.isEmpty()) {
            guardarCache(cacheKey, resultado);
        }
        return resultado;
    }

    /**
     * Interpreta búsquedas abiertas o descriptivas en lenguaje natural (ej. "pop ochentoso tipo michael jackson").
     */
    public List<SugerenciaIa> interpretarBusquedaNatural(String consulta) {
        if (!iaActiva() || consulta == null || consulta.isBlank()) {
            return List.of();
        }
        String limpia = consulta.trim();
        // Solo invocamos IA en búsquedas descriptivas (3+ palabras) para que nombres directos respondan en <300ms
        if (limpia.split("\\s+").length < 3) {
            return List.of();
        }

        String cacheKey = "q:" + limpia.toLowerCase(Locale.ROOT);
        List<SugerenciaIa> enCache = leerCache(cacheKey);
        if (enCache != null) {
            return enCache;
        }

        String prompt = """
                El usuario busca música en YouTube con esta consulta: "%s".
                Devolvé 8 canciones oficiales reales que respondan exactamente a lo que pide (si nombra a un artista, priorizá sus temas oficiales más conocidos; sin villancicos ni compilados).
                Respondé ÚNICAMENTE un arreglo JSON válido:
                [{"artista":"Nombre","cancion":"Título","motivo":"Sugerido por IA Gemini"}]
                """.formatted(limpiarComillas(limpia));

        List<SugerenciaIa> resultado = consultarGemini(prompt);
        if (!resultado.isEmpty()) {
            guardarCache(cacheKey, resultado);
        }
        return resultado;
    }

    private List<SugerenciaIa> consultarGemini(String prompt) {
        List<String> modelos = List.of(modeloPrimario, "gemini-2.0-flash");
        for (String mod : modelos) {
            try {
                GeminiRequest req = new GeminiRequest(
                        List.of(new Content(List.of(new Part(prompt)))),
                        new GenerationConfig("application/json", 0.45, 650)
                );

                GeminiResponse resp = geminiClient.post()
                        .uri("/v1beta/models/{model}:generateContent?key={key}", mod, apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(req)
                        .retrieve()
                        .body(GeminiResponse.class);

                String texto = extraerTextoRespuesta(resp);
                List<SugerenciaIa> parseadas = parsearSugerenciasJson(texto);
                if (!parseadas.isEmpty()) {
                    return parseadas;
                }
            } catch (Exception ignored) {
                // Si el modelo primario da 404/429 probamos el fallback o devolvemos vacío sin romper el flujo
            }
        }
        return List.of();
    }

    static List<SugerenciaIa> parsearSugerenciasJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        List<SugerenciaIa> resultado = new ArrayList<>();
        Matcher matcher = ITEM_JSON_PATTERN.matcher(json);
        while (matcher.find()) {
            String artista = matcher.group(1).trim();
            String cancion = matcher.group(2).trim();
            String motivo = matcher.group(3) != null && !matcher.group(3).isBlank()
                    ? matcher.group(3).trim()
                    : "Curado por Gemini IA";
            if (!artista.isEmpty() && !cancion.isEmpty()) {
                resultado.add(new SugerenciaIa(artista, cancion, motivo));
            }
        }
        return resultado;
    }

    private String extraerTextoRespuesta(GeminiResponse resp) {
        if (resp == null || resp.candidates() == null || resp.candidates().isEmpty()) {
            return "";
        }
        Candidate primero = resp.candidates().get(0);
        if (primero == null || primero.content() == null || primero.content().parts() == null
                || primero.content().parts().isEmpty()) {
            return "";
        }
        String text = primero.content().parts().get(0).text();
        return text == null ? "" : text;
    }

    private List<SugerenciaIa> leerCache(String key) {
        CacheEntry entry = cache.get(key);
        if (entry == null) return null;
        if (Instant.now().isAfter(entry.expiraEn())) {
            cache.remove(key);
            return null;
        }
        return entry.sugerencias();
    }

    private void guardarCache(String key, List<SugerenciaIa> sugerencias) {
        if (cache.size() > 120) {
            cache.clear();
        }
        cache.put(key, new CacheEntry(List.copyOf(sugerencias), Instant.now().plus(CACHE_TTL)));
    }

    private String limpiarComillas(String texto) {
        if (texto == null) return "";
        return texto.replace("\"", "'").trim();
    }

    private String descripcionEstilo(Categoria cat) {
        if (cat == null) return "Pop y hits actuales";
        return switch (cat) {
            case POP -> "Pop, Dance Pop, Funk Pop y R&B melódico";
            case MIX_URBANO -> "Urbano Latino, Reggaetón, Trap, Hip-Hop y R&B";
            case SYNTH_PHONK -> "Synthwave, Retrowave y Electrónica nocturna para manejar";
            case DRIFT_PHONK -> "Drift Phonk y Bass para autos";
            case PHONK_HOUSE -> "Phonk House, Slap House y EDM energético";
            case DARK_PHONK -> "Dark Phonk agresivo para entrenamiento";
        };
    }

    private record GeminiRequest(List<Content> contents, GenerationConfig generationConfig) {}

    private record Content(List<Part> parts) {}

    private record Part(String text) {}

    private record GenerationConfig(String responseMimeType, double temperature, int maxOutputTokens) {}

    private record GeminiResponse(List<Candidate> candidates) {}

    private record Candidate(Content content) {}
}
