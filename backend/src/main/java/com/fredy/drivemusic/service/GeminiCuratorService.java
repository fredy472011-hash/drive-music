package com.fredy.drivemusic.service;

import com.fredy.drivemusic.model.Categoria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Integración opcional y 100% gratuita ($0/mes) con Google Gemini API (Google AI Studio Free Tier).
 * Si GEMINI_API_KEY no está configurada o alcanza el límite diario gratuito (HTTP 429),
 * devuelve lista vacía sin romper el flujo para hacer fallback transparente a Deezer + YouTube.
 */
@Service
public class GeminiCuratorService {

    private static final Logger log = LoggerFactory.getLogger(GeminiCuratorService.class);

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
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(12));

        this.geminiClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(factory)
                .build();
    }

    public boolean iaActiva() {
        return !apiKey.isEmpty();
    }

    /**
     * Recomienda canciones reales alineadas con la canción que está sonando, su época y energía exacta,
     * teniendo en cuenta también los artistas que le gustan al usuario.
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
        String tituloBase = (tituloActual == null || tituloActual.isBlank()) ? artistaBase : tituloActual.trim();
        String cacheKey = "rec:" + artistaBase.toLowerCase(Locale.ROOT) + ":"
                + tituloBase.toLowerCase(Locale.ROOT) + ":" + estiloObjetivo;
        List<SugerenciaIa> enCache = leerCache(cacheKey);
        if (enCache != null) {
            return enCache;
        }

        String favs = (artistasFavoritos == null || artistasFavoritos.isEmpty())
                ? artistaBase
                : String.join(", ", artistasFavoritos.stream().limit(5).toList());

        String prompt = """
                Actuá como DJ y curador musical experto.
                El usuario está escuchando "%s" de "%s" (estilo: %s).
                Otros artistas que suele marcar con Me gusta: %s.
                Sugerí exactamente 10 canciones oficiales reales que suenen MUY bien después de "%s":
                - Incluí 2 otros éxitos famosos de "%s" (distintos de "%s").
                - Incluí 8 éxitos icónicos o muy afines en ritmo, época y onda a "%s" de "%s" (sin mezclar reggaetón/urbano con pop ochentoso, ni bandas sonoras infantiles, ni canciones menores de relleno).
                - Cada artista distinto (excepto los 2 de "%s").
                - Prohibido temas navideños, compilados de 1 hora, karaoke o covers.
                Respondé ÚNICAMENTE un arreglo JSON válido con este formato exacto:
                [{"artista":"Nombre","cancion":"Título","motivo":"Razón corta en español (máx 34 caracteres)"}]
                """.formatted(
                limpiarComillas(tituloBase),
                limpiarComillas(artistaBase),
                descripcionEstilo(estiloObjetivo),
                limpiarComillas(favs),
                limpiarComillas(tituloBase),
                limpiarComillas(artistaBase),
                limpiarComillas(tituloBase),
                limpiarComillas(tituloBase),
                limpiarComillas(artistaBase),
                limpiarComillas(artistaBase)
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
        Set<String> modelos = new LinkedHashSet<>();
        modelos.add(modeloPrimario);
        modelos.add("gemini-2.5-flash-lite");
        modelos.add("gemini-2.0-flash");

        for (String mod : modelos) {
            try {
                boolean soportaThinkingConfig = mod.contains("2.5");
                GenerationConfig config = soportaThinkingConfig
                        ? new GenerationConfig("application/json", 0.5, 2048, new ThinkingConfig(0))
                        : new GenerationConfig("application/json", 0.5, 2048, null);

                GeminiRequest req = new GeminiRequest(
                        List.of(new Content(List.of(new Part(prompt)))),
                        config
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
                    log.info("Gemini IA ({}) devolvió {} sugerencias", mod, parseadas.size());
                    return parseadas;
                }
                log.warn("Gemini IA ({}) respondió vacío o JSON no parseable", mod);
            } catch (Exception ex) {
                log.warn("Fallo al consultar Gemini IA ({}): {}", mod, ex.getClass().getSimpleName());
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

    private record ThinkingConfig(int thinkingBudget) {}

    private record GenerationConfig(
            String responseMimeType,
            double temperature,
            int maxOutputTokens,
            ThinkingConfig thinkingConfig) {}

    private record GeminiResponse(List<Candidate> candidates) {}

    private record Candidate(Content content) {}
}
