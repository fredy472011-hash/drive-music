package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.TrackEntity;
import com.fredy.drivemusic.model.Categoria;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class YouTubeDiscoveryService {

    public record ArtistaSemilla(String nombre, Categoria categoria) {}

    private record CanalFuente(String channelId, String artistaPorDefecto, Categoria categoria, String etiqueta) {}

    private record EstiloExploracion(String query, Categoria categoria, String etiqueta) {}

    private static final List<CanalFuente> CANALES_CURADOS = List.of(
            new CanalFuente("UCjRkBjbbkXF4jQf9DJkKk7Q", "SVRGE", Categoria.DARK_PHONK, "Phonk / Bass"),
            new CanalFuente("UC_aEa8K-EOJ3D6gOs7HcyNg", "NoCopyrightSounds", Categoria.PHONK_HOUSE, "Electrónica / Energía"),
            new CanalFuente("UCJ6td3C9QlPO9O_J5dF4ZzA", "Monstercat", Categoria.DRIFT_PHONK, "Bass / Drift"),
            new CanalFuente("UC5nc_ZtjKW1htCVZVRxlQAQ", "MrSuicideSheep", Categoria.SYNTH_PHONK, "Night Drive"),
            new CanalFuente("UCSJ4gkVC6NrvII8umztf0Ow", "Lofi Girl", Categoria.SYNTH_PHONK, "Synthwave / Chill")
    );

    private static final Map<Categoria, String> QUERIES_API = Map.of(
            Categoria.DRIFT_PHONK, "drift phonk car edit music",
            Categoria.PHONK_HOUSE, "phonk house bass music",
            Categoria.DARK_PHONK, "dark phonk aggressive music",
            Categoria.SYNTH_PHONK, "synthwave night drive music",
            Categoria.MIX_URBANO, "hip hop r&b car night drive remix",
            Categoria.POP, "pop hits official music video"
    );

    private static final List<EstiloExploracion> ESTILOS_EXPLORACION = List.of(
            new EstiloExploracion("pop dance hits official audio", Categoria.POP, "Nuevo estilo · Pop"),
            new EstiloExploracion("synthwave retrowave night drive official", Categoria.SYNTH_PHONK, "Nuevo estilo · Synth"),
            new EstiloExploracion("hip hop r&b night drive official audio", Categoria.MIX_URBANO, "Nuevo estilo · Urbano"),
            new EstiloExploracion("melodic house driving music official", Categoria.PHONK_HOUSE, "Nuevo estilo · House")
    );

    private static final List<String> PALABRAS_BLOQUEADAS = List.of(
            "#shorts", "1 hour", "2 hours", "3 hours", "10 hours",
            "full album", "reaction", "tutorial", "karaoke", "type beat"
    );

    private final RestClient youtubeWebClient;
    private final RestClient youtubeApiClient;
    private final RestClient deezerClient;
    private final String apiKey;

    public YouTubeDiscoveryService(@Value("${app.youtube.api-key:}") String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.youtubeWebClient = RestClient.builder().baseUrl("https://www.youtube.com").build();
        this.youtubeApiClient = RestClient.builder().baseUrl("https://www.googleapis.com/youtube/v3").build();
        this.deezerClient = RestClient.builder().baseUrl("https://api.deezer.com").build();
    }

    public boolean apiActiva() {
        return !apiKey.isEmpty();
    }

    public record ResultadoDescubrimiento(List<TrackEntity> candidatos, String fuente) {}

    /**
     * Detecta el género musical usando reglas explícitas y el catálogo público de Deezer.
     */
    public Categoria detectarCategoria(String artista, String titulo, Categoria sugerida) {
        if (sugerida != null) {
            return sugerida;
        }
        String texto = ((artista == null ? "" : artista) + " " + (titulo == null ? "" : titulo))
                .toLowerCase(Locale.ROOT);

        Categoria porPalabras = detectarCategoriaPorPalabras(texto);
        if (porPalabras == Categoria.DARK_PHONK || porPalabras == Categoria.PHONK_HOUSE
                || porPalabras == Categoria.DRIFT_PHONK || porPalabras == Categoria.SYNTH_PHONK) {
            return porPalabras;
        }

        Categoria desdeDeezer = detectarCategoriaEnDeezer(artista, titulo);
        if (desdeDeezer != null) {
            return desdeDeezer;
        }

        return porPalabras != null ? porPalabras : Categoria.POP;
    }

    static Categoria detectarCategoriaPorPalabras(String texto) {
        if (texto == null) return null;
        String lower = texto.toLowerCase(Locale.ROOT);
        if (lower.contains("dark phonk")) return Categoria.DARK_PHONK;
        if (lower.contains("phonk house")) return Categoria.PHONK_HOUSE;
        if (lower.contains("phonk")) return Categoria.DRIFT_PHONK;
        if (lower.contains("synthwave") || lower.contains("retrowave")
                || lower.contains("lofi") || lower.contains("vaporwave")
                || lower.contains("chillwave")) {
            return Categoria.SYNTH_PHONK;
        }
        if (lower.contains("rap") || lower.contains("hip hop") || lower.contains("hip-hop")
                || lower.contains("trap") || lower.contains("reggaeton") || lower.contains("r&b")
                || lower.contains("urbano") || lower.contains("drill")) {
            return Categoria.MIX_URBANO;
        }
        if (lower.contains("house") || lower.contains("techno") || lower.contains("edm")
                || lower.contains("electro")) {
            return Categoria.PHONK_HOUSE;
        }
        return null;
    }

    private Categoria detectarCategoriaEnDeezer(String artista, String titulo) {
        try {
            String query = limpiarParaBusqueda(artista + " " + limpiarTituloParaBusqueda(titulo));
            if (query.isBlank()) return null;

            DeezerTrackSearch search = deezerClient.get()
                    .uri("/search/track?q={q}&limit=1", query)
                    .retrieve()
                    .body(DeezerTrackSearch.class);
            if (search == null || search.data() == null || search.data().isEmpty()) {
                return null;
            }
            DeezerTrack track = search.data().get(0);
            if (track.album() == null || track.album().id() <= 0) {
                return null;
            }

            DeezerAlbum album = deezerClient.get()
                    .uri("/album/{id}", track.album().id())
                    .retrieve()
                    .body(DeezerAlbum.class);
            if (album == null || album.genre_id() <= 0) {
                return null;
            }
            return mapearGenreIdDeezer(album.genre_id());
        } catch (Exception ex) {
            return null;
        }
    }

    static Categoria mapearGenreIdDeezer(int genreId) {
        return switch (genreId) {
            case 132, 85, 152, 113 -> Categoria.POP;
            case 116, 165, 197, 144 -> Categoria.MIX_URBANO;
            case 106 -> Categoria.SYNTH_PHONK;
            default -> null;
        };
    }

    public ResultadoDescubrimiento descubrir(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario) {

        if (apiActiva()) {
            List<TrackEntity> desdeApi = buscarConDeezerYYouTube(filtroExplicito, semillas, consultaUsuario);
            if (!desdeApi.isEmpty()) {
                String fuente = (consultaUsuario != null && !consultaUsuario.isBlank())
                        ? "YouTube Data API v3"
                        : "Deezer Similares + YouTube";
                return new ResultadoDescubrimiento(desdeApi, fuente);
            }
        }

        List<TrackEntity> desdeRss = leerCanalesRss(filtroExplicito);
        return new ResultadoDescubrimiento(desdeRss, "Canales de música");
    }

    /**
     * Descubre hits reales de artistas similares en Deezer y los busca en YouTube con su género real.
     */
    public List<TrackEntity> descubrirSimilaresParaArtista(String artista, Categoria categoriaBase) {
        if (!apiActiva() || artista == null || artista.isBlank()) {
            return List.of();
        }
        Categoria base = categoriaBase != null ? categoriaBase : detectarCategoria(artista, "", null);
        List<DeezerArtist> relacionados = new ArrayList<>(buscarArtistasSimilaresDeezerObj(artista));
        Collections.shuffle(relacionados);

        List<TrackEntity> resultado = new ArrayList<>();
        Set<String> artistasUsados = new LinkedHashSet<>();
        artistasUsados.add(artista.toLowerCase(Locale.ROOT));

        int limite = Math.min(4, relacionados.size());
        for (int i = 0; i < limite; i++) {
            DeezerArtist rel = relacionados.get(i);
            if (!artistasUsados.add(rel.name().toLowerCase(Locale.ROOT))) continue;

            String hit = obtenerTopTituloDeezer(rel.id());
            String query = hit != null && !hit.isBlank()
                    ? rel.name() + " - " + hit + " official"
                    : rel.name() + " official audio";
            Categoria catTema = detectarCategoria(rel.name(), hit == null ? "" : hit, null);
            if (catTema == Categoria.POP && (base == Categoria.DRIFT_PHONK || base == Categoria.DARK_PHONK || base == Categoria.PHONK_HOUSE)) {
                catTema = base;
            }

            List<TrackEntity> hallados = buscarEnYouTubeApi(
                    query,
                    catTema,
                    2,
                    "Similar a " + artista,
                    rel.name()
            );
            if (!hallados.isEmpty()) {
                resultado.add(hallados.get(0));
            }
        }

        if (resultado.isEmpty()) {
            resultado.addAll(buscarEnYouTubeApi(artista + " official audio", base, 3, "Basado en " + artista, null));
        }
        return resultado;
    }

    private List<TrackEntity> buscarConDeezerYYouTube(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario) {

        if (consultaUsuario != null && !consultaUsuario.isBlank()) {
            String query = consultaUsuario.trim();
            List<TrackEntity> crudos = buscarEnYouTubeApi(
                    query,
                    filtroExplicito != null ? filtroExplicito : Categoria.POP,
                    12,
                    "Búsqueda",
                    null
            );
            if (filtroExplicito != null || crudos.isEmpty()) {
                return crudos;
            }
            // Como máximo 1 llamada a Deezer para la categoría base de la búsqueda (< 400ms)
            TrackEntity primero = crudos.get(0);
            Categoria catBaseBusqueda = detectarCategoria(primero.getArtista(), primero.getTitulo(), null);
            List<TrackEntity> clasificados = new ArrayList<>(crudos.size());
            for (TrackEntity t : crudos) {
                Categoria porPalabras = detectarCategoriaPorPalabras(t.getArtista() + " " + t.getTitulo());
                Categoria catFinal = porPalabras != null ? porPalabras : catBaseBusqueda;
                clasificados.add(new TrackEntity(
                        t.getId(),
                        t.getYoutubeId(),
                        t.getTitulo(),
                        t.getArtista(),
                        t.getCanal(),
                        catFinal,
                        t.getEtiqueta(),
                        t.getPuntajeBase(),
                        t.getOrigen()
                ));
            }
            return clasificados;
        }

        List<TrackEntity> acumulados = new ArrayList<>();
        Set<String> artistasConsultados = new LinkedHashSet<>();

        if (semillas != null && !semillas.isEmpty()) {
            // La semilla #1 (la más reciente) SIEMPRE entra para respetar tu último Me gusta o URL
            List<ArtistaSemilla> seleccion = new ArrayList<>();
            seleccion.add(semillas.get(0));
            if (semillas.size() > 1) {
                List<ArtistaSemilla> resto = new ArrayList<>(semillas.subList(1, semillas.size()));
                Collections.shuffle(resto);
                for (int i = 0; i < Math.min(2, resto.size()); i++) {
                    seleccion.add(resto.get(i));
                }
            }

            for (ArtistaSemilla semilla : seleccion) {
                List<DeezerArtist> relacionados = new ArrayList<>(buscarArtistasSimilaresDeezerObj(semilla.nombre()));
                Collections.shuffle(relacionados);
                Categoria catBase = filtroExplicito != null ? filtroExplicito : semilla.categoria();

                int tomados = 0;
                for (DeezerArtist rel : relacionados) {
                    if (!artistasConsultados.add(rel.name().toLowerCase(Locale.ROOT))) continue;

                    String hit = obtenerTopTituloDeezer(rel.id());
                    String query = hit != null && !hit.isBlank()
                            ? rel.name() + " - " + hit + " official"
                            : rel.name() + " music";
                    Categoria catReal = filtroExplicito != null ? filtroExplicito : catBase;

                    List<TrackEntity> hallados = buscarEnYouTubeApi(
                            query,
                            catReal,
                            2,
                            "Para vos · " + semilla.nombre(),
                            rel.name()
                    );
                    if (!hallados.isEmpty()) {
                        acumulados.add(hallados.get(0));
                        tomados++;
                        if (tomados >= 2) break;
                    }
                }
            }
        }

        // Sumamos 2 temas de exploración de un estilo distinto para variedad real
        List<EstiloExploracion> estilos = new ArrayList<>(ESTILOS_EXPLORACION.stream()
                .filter(e -> filtroExplicito == null || e.categoria() == filtroExplicito)
                .toList());
        if (estilos.isEmpty()) {
            estilos.addAll(ESTILOS_EXPLORACION);
        }
        Collections.shuffle(estilos);
        EstiloExploracion exploracion = estilos.get(0);
        acumulados.addAll(buscarEnYouTubeApi(
                exploracion.query(),
                filtroExplicito != null ? filtroExplicito : exploracion.categoria(),
                2,
                exploracion.etiqueta(),
                null
        ));

        if (acumulados.isEmpty()) {
            Categoria obj = filtroExplicito != null ? filtroExplicito : Categoria.POP;
            acumulados.addAll(buscarEnYouTubeApi(QUERIES_API.get(obj), obj, 6, "Recomendado", null));
        }

        Collections.shuffle(acumulados);
        return acumulados;
    }

    List<DeezerArtist> buscarArtistasSimilaresDeezerObj(String nombreArtista) {
        try {
            DeezerArtistSearch search = deezerClient.get()
                    .uri("/search/artist?q={q}&limit=1", nombreArtista)
                    .retrieve()
                    .body(DeezerArtistSearch.class);
            if (search == null || search.data() == null || search.data().isEmpty()) {
                return List.of();
            }

            long artistId = search.data().get(0).id();
            DeezerArtistSearch related = deezerClient.get()
                    .uri("/artist/{id}/related?limit=12", artistId)
                    .retrieve()
                    .body(DeezerArtistSearch.class);
            if (related == null || related.data() == null) {
                return List.of();
            }
            return related.data();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String obtenerTopTituloDeezer(long artistId) {
        try {
            DeezerTrackSearch top = deezerClient.get()
                    .uri("/artist/{id}/top?limit=5", artistId)
                    .retrieve()
                    .body(DeezerTrackSearch.class);
            if (top == null || top.data() == null || top.data().isEmpty()) {
                return null;
            }
            List<DeezerTrack> lista = new ArrayList<>(top.data());
            Collections.shuffle(lista);
            return lista.get(0).title();
        } catch (Exception ex) {
            return null;
        }
    }

    private List<TrackEntity> buscarEnYouTubeApi(
            String query,
            Categoria objetivo,
            int maxResults,
            String etiqueta,
            String artistaForzado) {
        try {
            YouTubeSearchResponse resp = youtubeApiClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search")
                            .queryParam("part", "snippet")
                            .queryParam("type", "video")
                            .queryParam("videoCategoryId", "10")
                            .queryParam("videoEmbeddable", "true")
                            .queryParam("maxResults", maxResults)
                            .queryParam("q", query)
                            .queryParam("key", apiKey)
                            .build())
                    .retrieve()
                    .body(YouTubeSearchResponse.class);

            if (resp == null || resp.items() == null) {
                return List.of();
            }

            List<TrackEntity> lista = new ArrayList<>();
            for (SearchItem item : resp.items()) {
                if (item.id() == null || item.id().videoId() == null || item.snippet() == null) continue;
                String titulo = limpiarHtml(item.snippet().title());
                if (esVideoNoDeseado(titulo)) continue;

                String canal = limpiarHtml(item.snippet().channelTitle());
                String artista = (artistaForzado != null && !artistaForzado.isBlank())
                        ? artistaForzado.trim()
                        : extraerArtistaDeTitulo(titulo, canal);

                lista.add(new TrackEntity(
                        "yt-" + UUID.randomUUID().toString().substring(0, 8),
                        item.id().videoId(),
                        limitarTexto(titulo, 200),
                        limitarTexto(artista, 100),
                        limitarTexto(canal, 100),
                        objetivo,
                        limitarTexto(etiqueta, 48),
                        13,
                        "YOUTUBE_API"
                ));
            }
            return lista;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<TrackEntity> leerCanalesRss(Categoria filtro) {
        List<CanalFuente> canales = new ArrayList<>(CANALES_CURADOS.stream()
                .filter(c -> filtro == null || c.categoria() == filtro)
                .toList());
        if (canales.isEmpty()) {
            canales.addAll(CANALES_CURADOS);
        }
        Collections.shuffle(canales);

        List<TrackEntity> candidatos = new ArrayList<>();
        int limiteCanales = Math.min(3, canales.size());
        for (int i = 0; i < limiteCanales; i++) {
            candidatos.addAll(leerFeedDeCanal(canales.get(i)));
        }
        Collections.shuffle(candidatos);
        return candidatos;
    }

    private List<TrackEntity> leerFeedDeCanal(CanalFuente canal) {
        try {
            String xml = youtubeWebClient.get()
                    .uri("/feeds/videos.xml?channel_id={id}", canal.channelId())
                    .retrieve()
                    .body(String.class);
            if (xml == null || xml.isBlank()) return List.of();

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setNamespaceAware(true);
            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

            NodeList entries = doc.getElementsByTagName("entry");
            List<TrackEntity> resultado = new ArrayList<>();
            int maxPorCanal = Math.min(4, entries.getLength());
            for (int i = 0; i < maxPorCanal; i++) {
                Element entry = (Element) entries.item(i);
                String videoId = textoTag(entry, "yt:videoId");
                String titulo = textoTag(entry, "title");
                if (videoId == null || titulo == null) continue;
                String lower = titulo.toLowerCase(Locale.ROOT);
                if (esVideoNoDeseado(titulo) || lower.contains("christmas") || lower.contains("holiday")) {
                    continue;
                }

                String artista = extraerArtistaDeTitulo(titulo, canal.artistaPorDefecto());
                resultado.add(new TrackEntity(
                        "rss-" + UUID.randomUUID().toString().substring(0, 8),
                        videoId,
                        limitarTexto(titulo, 200),
                        limitarTexto(artista, 100),
                        canal.artistaPorDefecto(),
                        canal.categoria(),
                        canal.etiqueta(),
                        9,
                        "RSS"
                ));
            }
            return resultado;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private boolean esVideoNoDeseado(String titulo) {
        if (titulo == null) return true;
        String lower = titulo.toLowerCase(Locale.ROOT);
        for (String palabra : PALABRAS_BLOQUEADAS) {
            if (lower.contains(palabra)) return true;
        }
        return false;
    }

    static String extraerArtistaDeTitulo(String titulo, String fallback) {
        if (titulo != null && titulo.contains(" - ")) {
            String parte = titulo.split(" - ", 2)[0].trim();
            if (!parte.isBlank() && parte.length() <= 45) {
                return parte;
            }
        }
        return (fallback == null || fallback.isBlank()) ? "Varios" : fallback;
    }

    private String limpiarTituloParaBusqueda(String titulo) {
        if (titulo == null) return "";
        String limpio = titulo;
        if (limpio.contains(" - ")) {
            limpio = limpio.split(" - ", 2)[1];
        }
        return limpio
                .replaceAll("\\([^)]*\\)", " ")
                .replaceAll("\\[[^]]*\\]", " ")
                .replaceAll("(?i)(official|music video|lyric video|lyrics|audio|hd|4k|vevo)", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String limpiarParaBusqueda(String texto) {
        return texto == null ? "" : texto.replaceAll("\\s+", " ").trim();
    }

    private String textoTag(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) return null;
        return nodes.item(0).getTextContent().trim();
    }

    private String limitarTexto(String texto, int max) {
        if (texto == null) return "";
        return texto.length() <= max ? texto : texto.substring(0, max - 3) + "...";
    }

    static String limpiarHtml(String texto) {
        if (texto == null) return "";
        return texto
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    record DeezerArtist(long id, String name) {}

    private record DeezerArtistSearch(List<DeezerArtist> data) {}

    private record DeezerTrackSearch(List<DeezerTrack> data) {}

    private record DeezerTrack(String title, DeezerAlbumRef album) {}

    private record DeezerAlbumRef(long id) {}

    private record DeezerAlbum(int genre_id) {}

    private record YouTubeSearchResponse(List<SearchItem> items) {}

    private record SearchItem(SearchId id, SearchSnippet snippet) {}

    private record SearchId(String videoId) {}

    private record SearchSnippet(String title, String channelTitle) {}
}
