package com.fredy.drivemusic.service;

import com.fredy.drivemusic.model.Categoria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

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
 * Usa los modelos vigentes (gemini-3.5-flash-lite, gemini-3.8-flash, gemini-flash-latest) y, si fuera necesario,
 * autodescubre modelos Flash disponibles para la clave vía /v1beta/models.
 */
@Service
public class GeminiCuratorService {

    private static final Logger log = LoggerFactory.getLogger(GeminiCuratorService.class);

    public record SugerenciaIa(String artista, String cancion, String motivo) {}

    private record CacheEntry(List<SugerenciaIa> sugerencias, Instant expiraEn) {}

    private static final Pattern OBJECT_PATTERN = Pattern.compile("\\{[^{}]+\\}");
    private static final Pattern ARTISTA_PATTERN = Pattern.compile("\"artista\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern CANCION_PATTERN = Pattern.compile("\"cancion\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern MOTIVO_PATTERN = Pattern.compile("\"motivo\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    private static final Duration CACHE_TTL = Duration.ofMinutes(25);
    private static final Duration DISCOVERY_TTL = Duration.ofHours(6);

    private final RestClient geminiClient;
    private final String apiKey;
    private final String modeloPrimario;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private volatile List<String> modelosDescubiertos = List.of();
    private volatile Instant descubrimientoExpiraEn = Instant.EPOCH;

    public GeminiCuratorService(
            @Value("${app.ai.gemini-api-key:}") String apiKey,
            @Value("${app.ai.gemini-model:gemini-3.5-flash-lite}") String modeloPrimario) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modeloPrimario = (modeloPrimario == null || modeloPrimario.isBlank())
                ? "gemini-3.5-flash-lite"
                : modeloPrimario.trim();

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(15));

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
        return curarParaCancionActual(artistaActual, tituloActual, estiloObjetivo, artistasFavoritos, List.of());
    }

    public List<SugerenciaIa> curarParaCancionActual(
            String artistaActual,
            String tituloActual,
            Categoria estiloObjetivo,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas) {
        return curarParaCancionActual(
                artistaActual,
                tituloActual,
                estiloObjetivo,
                artistasFavoritos,
                ultimasCancionesFavoritas,
                List.of()
        );
    }

    public List<SugerenciaIa> curarParaCancionActual(
            String artistaActual,
            String tituloActual,
            Categoria estiloObjetivo,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas,
            List<String> topCancionesEscuchadas) {
        return curarParaCancionActual(
                artistaActual,
                tituloActual,
                estiloObjetivo,
                artistasFavoritos,
                ultimasCancionesFavoritas,
                topCancionesEscuchadas,
                List.of()
        );
    }

    public List<SugerenciaIa> curarParaCancionActual(
            String artistaActual,
            String tituloActual,
            Categoria estiloObjetivo,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas,
            List<String> topCancionesEscuchadas,
            List<String> evitarCancionesYArtistas) {
        if (!iaActiva()) {
            return List.of();
        }

        String artistaBase = (artistaActual == null || artistaActual.isBlank()) ? "Varios" : artistaActual.trim();
        String tituloBase = (tituloActual == null || tituloActual.isBlank()) ? artistaBase : tituloActual.trim();

        String topEscuchadasTexto = (topCancionesEscuchadas == null || topCancionesEscuchadas.isEmpty())
                ? ""
                : String.join("; ", topCancionesEscuchadas.stream().limit(5).toList());
        String topCacheSuffix = topEscuchadasTexto.isEmpty()
                ? ""
                : ":" + Integer.toHexString(topEscuchadasTexto.hashCode());

        String evitarTexto = (evitarCancionesYArtistas == null || evitarCancionesYArtistas.isEmpty())
                ? ""
                : String.join("; ", evitarCancionesYArtistas.stream().limit(10).toList());
        String evitarCacheSuffix = evitarTexto.isEmpty()
                ? ""
                : ":no:" + Integer.toHexString(evitarTexto.hashCode());

        String cacheKey = "rec:" + artistaBase.toLowerCase(Locale.ROOT) + ":"
                + tituloBase.toLowerCase(Locale.ROOT) + ":" + estiloObjetivo + topCacheSuffix + evitarCacheSuffix;
        List<SugerenciaIa> enCache = leerCache(cacheKey);
        if (enCache != null) {
            return enCache;
        }

        String favs = (artistasFavoritos == null || artistasFavoritos.isEmpty())
                ? artistaBase
                : String.join(", ", artistasFavoritos.stream().limit(6).toList());

        String cancionesFavTexto = (ultimasCancionesFavoritas == null || ultimasCancionesFavoritas.isEmpty())
                ? artistaBase + " - " + tituloBase
                : String.join("; ", ultimasCancionesFavoritas.stream().limit(10).toList());

        String lineaTopEscuchadas = topEscuchadasTexto.isEmpty()
                ? ""
                : "\nCanciones que MÁS MINUTOS escucha (preferencia real de escucha): " + limpiarComillas(topEscuchadasTexto) + ".";

        String estiloDesc = descripcionEstilo(estiloObjetivo);
        String lineaEvitar = evitarTexto.isEmpty()
                ? ""
                : "\n                - PROHIBIDO sugerir canciones de estos artistas o temas que el usuario marcó como \"No es lo mío\", ni canciones muy parecidas a esos temas rechazados: "
                        + limpiarComillas(evitarTexto) + ".";

        String prompt = """
                Actuá como DJ y curador musical experto en coherencia acústica y semántica, complementando el Automix de YouTube Music.
                El usuario está escuchando AHORA: "%s" de "%s" (estilo: %s).
                Artistas favoritos: %s.
                Sus últimos Me gusta reales (su ADN musical exacto): %s.%s

                Sugerí exactamente 10 canciones OFICIALES DE ESTUDIO reales que le van a encantar y mantengan la vibra exacta de lo que está escuchando + sus últimos Me gusta:
                - COHERENCIA ACÚSTICA OBLIGATORIA: mantené el mismo tempo/BPM aproximado, época, nivel de energía, instrumentación (sintetizadores, bajos, percusión) y tipo de voz que "%s" de "%s". Evitá saltos bruscos de clima o velocidad (ej. no mezcles baladas R&B lentas si suena Synth-Pop/Dance-Pop rápido, ni temas acústicos tranquilos si suena Phonk/EDM pesado).
                - TODAS las 10 canciones DEBEN pertenecer estrictamente al género/estilo actual (%s). No mezcles canciones de otros géneros aunque figuren en sus Me gusta históricos.
                - Incluí 2 otros éxitos famosos de "%s" (distintos de "%s") que compartan esa misma energía.
                - Incluí 8 éxitos icónicos o joyas afines en ritmo, textura sonora y onda (no sugieras bandas sonoras infantiles ni idiomas aleatorios).
                - Cada artista distinto (excepto los 2 de "%s").
                - Prohibido: temas en vivo ("live", "on stage"), navideños, compilados de 1 hora, karaoke, covers, instrumentales o versiones slowed/sped up.
                - Prohibido repetir exactamente cualquiera de las canciones de su lista de últimos Me gusta.%s
                Respondé ÚNICAMENTE un arreglo JSON válido con este formato exacto:
                [{"artista":"Nombre","cancion":"Título","motivo":"Razón corta en español (máx 34 caracteres)"}]
                """.formatted(
                limpiarComillas(tituloBase),
                limpiarComillas(artistaBase),
                estiloDesc,
                limpiarComillas(favs),
                limpiarComillas(cancionesFavTexto),
                lineaTopEscuchadas,
                limpiarComillas(tituloBase),
                limpiarComillas(artistaBase),
                estiloDesc,
                limpiarComillas(artistaBase),
                limpiarComillas(tituloBase),
                limpiarComillas(artistaBase),
                lineaEvitar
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
        List<String> candidatos = construirListaModelos();
        int intentos = 0;

        for (String mod : candidatos) {
            if (intentos >= 4) break;
            intentos++;

            List<SugerenciaIa> res = llamarModelo(mod, prompt);
            if (!res.isEmpty()) {
                return res;
            }
        }

        // Si los nombres fijos fallaron, autodescubrir modelos disponibles para esta API key y reintentar
        List<String> descubiertos = descubrirModelosFlashDisponibles();
        for (String mod : descubiertos) {
            if (candidatos.contains(mod)) continue;
            if (intentos >= 6) break;
            intentos++;

            List<SugerenciaIa> res = llamarModelo(mod, prompt);
            if (!res.isEmpty()) {
                return res;
            }
        }
        return List.of();
    }

    private List<String> construirListaModelos() {
        Set<String> modelos = new LinkedHashSet<>();
        modelos.add(modeloPrimario);
        modelos.add("gemini-3.5-flash-lite");
        modelos.add("gemini-3.8-flash");
        modelos.add("gemini-flash-latest");
        if (Instant.now().isBefore(descubrimientoExpiraEn)) {
            modelos.addAll(modelosDescubiertos);
        }
        return new ArrayList<>(modelos);
    }

    private List<SugerenciaIa> llamarModelo(String modelId, String prompt) {
        try {
            // Payload limpio sin thinkingBudget deprecado: funciona en Gemini 3.x, alias latest y modelos Flash-Lite
            GeminiRequest req = new GeminiRequest(
                    List.of(new Content(List.of(new Part(prompt)))),
                    new GenerationConfig("application/json", 0.45, 2048)
            );

            GeminiResponse resp = geminiClient.post()
                    .uri("/v1beta/models/{model}:generateContent", modelId)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(req)
                    .retrieve()
                    .body(GeminiResponse.class);

            String texto = extraerTextoRespuesta(resp);
            List<SugerenciaIa> parseadas = parsearSugerenciasJson(texto);
            if (!parseadas.isEmpty()) {
                log.info("Gemini IA ({}) devolvió {} sugerencias", modelId, parseadas.size());
                return parseadas;
            }
            log.warn("Gemini IA ({}) respondió vacío o JSON no parseable (chars={})",
                    modelId, texto == null ? 0 : texto.length());
        } catch (RestClientResponseException ex) {
            String detalle = ex.getResponseBodyAsString();
            if (detalle != null && detalle.length() > 180) {
                detalle = detalle.substring(0, 180);
            }
            log.warn("Gemini IA ({}) devolvió HTTP {}: {}", modelId, ex.getStatusCode().value(), detalle);
        } catch (Exception ex) {
            log.warn("Fallo al consultar Gemini IA ({}): {} - {}",
                    modelId, ex.getClass().getSimpleName(), ex.getMessage());
        }
        return List.of();
    }

    private List<String> descubrirModelosFlashDisponibles() {
        if (Instant.now().isBefore(descubrimientoExpiraEn) && !modelosDescubiertos.isEmpty()) {
            return modelosDescubiertos;
        }
        try {
            ModelsListResponse resp = geminiClient.get()
                    .uri("/v1beta/models?pageSize=50")
                    .header("x-goog-api-key", apiKey)
                    .retrieve()
                    .body(ModelsListResponse.class);

            if (resp == null || resp.models() == null) {
                return List.of();
            }

            List<String> validos = new ArrayList<>();
            for (ModelInfo info : resp.models()) {
                if (info == null || info.name() == null || info.supportedGenerationMethods() == null) continue;
                if (!info.supportedGenerationMethods().contains("generateContent")) continue;
                String id = info.name().replaceFirst("^models/", "").trim();
                String lower = id.toLowerCase(Locale.ROOT);
                if (!lower.contains("flash")) continue;
                if (lower.contains("image") || lower.contains("tts") || lower.contains("audio")
                        || lower.contains("embedding") || lower.contains("live") || lower.contains("thinking-exp")
                        || lower.contains("2.0")) {
                    continue;
                }
                validos.add(id);
            }

            // Preferir flash-lite / modelos estables más recientes
            validos.sort((a, b) -> {
                int pa = a.contains("flash-lite") ? 0 : (a.contains("latest") ? 2 : 1);
                int pb = b.contains("flash-lite") ? 0 : (b.contains("latest") ? 2 : 1);
                if (pa != pb) return Integer.compare(pa, pb);
                return b.compareTo(a);
            });

            modelosDescubiertos = List.copyOf(validos);
            descubrimientoExpiraEn = Instant.now().plus(DISCOVERY_TTL);
            log.info("Gemini IA modelos Flash descubiertos: {}", validos);
            return modelosDescubiertos;
        } catch (Exception ex) {
            log.warn("No se pudo listar modelos Gemini: {}", ex.getClass().getSimpleName());
            return List.of();
        }
    }

    static List<SugerenciaIa> parsearSugerenciasJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        List<SugerenciaIa> resultado = new ArrayList<>();
        Matcher objMatcher = OBJECT_PATTERN.matcher(json);
        while (objMatcher.find()) {
            String obj = objMatcher.group();
            String artista = extraerCampo(ARTISTA_PATTERN, obj);
            String cancion = extraerCampo(CANCION_PATTERN, obj);
            String motivo = extraerCampo(MOTIVO_PATTERN, obj);

            if (artista != null && !artista.isBlank() && cancion != null && !cancion.isBlank()) {
                String motivoFinal = (motivo != null && !motivo.isBlank())
                        ? motivo.trim()
                        : "Curado por Gemini IA";
                resultado.add(new SugerenciaIa(artista.trim(), cancion.trim(), motivoFinal));
            }
        }
        return resultado;
    }

    private static String extraerCampo(Pattern pattern, String obj) {
        Matcher m = pattern.matcher(obj);
        if (!m.find()) return null;
        return m.group(1)
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\n", " ")
                .trim();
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
        StringBuilder sb = new StringBuilder();
        for (Part part : primero.content().parts()) {
            if (part != null && part.text() != null && !part.text().isBlank()) {
                sb.append(part.text());
            }
        }
        return sb.toString();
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

    private record GenerationConfig(
            String responseMimeType,
            double temperature,
            int maxOutputTokens) {}

    private record GeminiResponse(List<Candidate> candidates) {}

    private record Candidate(Content content) {}

    private record ModelsListResponse(List<ModelInfo> models) {}

    private record ModelInfo(String name, List<String> supportedGenerationMethods) {}
}
