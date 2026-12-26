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
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class YouTubeDiscoveryService {

    private record CanalFuente(String channelId, String artistaPorDefecto, Categoria categoria, String etiqueta) {}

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
            Categoria.MIX_URBANO, "hip hop r&b car night drive remix"
    );

    private static final List<String> ESTILOS_EXPLORACION = List.of(
            "melodic techno night drive music",
            "uk garage house night drive",
            "hip hop r&b remix car music",
            "future bass electronic driving music"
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

    public ResultadoDescubrimiento descubrir(
            Categoria categoriaPreferida,
            List<String> artistasFavoritos,
            String consultaUsuario) {

        if (apiActiva()) {
            List<TrackEntity> desdeApi = buscarConDeezerYYouTube(categoriaPreferida, artistasFavoritos, consultaUsuario);
            if (!desdeApi.isEmpty()) {
                String fuente = (consultaUsuario != null && !consultaUsuario.isBlank())
                        ? "YouTube Data API v3"
                        : "Deezer Similares + YouTube";
                return new ResultadoDescubrimiento(desdeApi, fuente);
            }
        }

        List<TrackEntity> desdeRss = leerCanalesRss(categoriaPreferida);
        return new ResultadoDescubrimiento(desdeRss, "Canales de música");
    }

    /**
     * Descubre temas similares a un artista recién agregado por el usuario.
     */
    public List<TrackEntity> descubrirSimilaresParaArtista(String artista, Categoria categoria) {
        if (!apiActiva() || artista == null || artista.isBlank()) {
            return List.of();
        }
        Categoria objetivo = categoria != null ? categoria : Categoria.MIX_URBANO;
        List<String> relacionados = new ArrayList<>(buscarArtistasSimilaresDeezer(artista));
        Collections.shuffle(relacionados);

        List<TrackEntity> resultado = new ArrayList<>();
        Set<String> artistasUsados = new LinkedHashSet<>();
        artistasUsados.add(artista.toLowerCase());

        // 2 canciones de artistas similares distintos + 1 canción distinta del mismo artista
        int limite = Math.min(3, relacionados.size());
        for (int i = 0; i < limite; i++) {
            String sim = relacionados.get(i);
            if (artistasUsados.add(sim.toLowerCase())) {
                List<TrackEntity> hallados = buscarEnYouTubeApi(sim + " official audio", objetivo, 1, "Similar a " + artista);
                resultado.addAll(hallados);
            }
        }
        if (resultado.isEmpty()) {
            resultado.addAll(buscarEnYouTubeApi(artista + " remix", objetivo, 3, "Basado en " + artista));
        }
        return resultado;
    }

    private List<TrackEntity> buscarConDeezerYYouTube(
            Categoria categoria,
            List<String> artistasFavoritos,
            String consultaUsuario) {

        Categoria objetivo = categoria != null ? categoria : Categoria.DRIFT_PHONK;

        if (consultaUsuario != null && !consultaUsuario.isBlank()) {
            return buscarEnYouTubeApi(consultaUsuario.trim(), objetivo, 6, "Búsqueda");
        }

        List<TrackEntity> acumulados = new ArrayList<>();
        Set<String> artistasConsultados = new LinkedHashSet<>();

        if (artistasFavoritos != null && !artistasFavoritos.isEmpty()) {
            // Tomamos hasta 3 artistas distintos de tus gustos (mezclados para variar)
            List<String> pool = new ArrayList<>(artistasFavoritos);
            Collections.shuffle(pool);
            int maxBases = Math.min(3, pool.size());

            for (int i = 0; i < maxBases; i++) {
                String base = pool.get(i);
                List<String> relacionados = new ArrayList<>(buscarArtistasSimilaresDeezer(base));
                Collections.shuffle(relacionados);

                int tomados = 0;
                for (String sim : relacionados) {
                    if (artistasConsultados.add(sim.toLowerCase())) {
                        // Solo 1 tema por artista similar para evitar listas repetidas de un mismo autor
                        acumulados.addAll(buscarEnYouTubeApi(sim + " music", objetivo, 1, "Para vos · " + base));
                        tomados++;
                        if (tomados >= 2) break;
                    }
                }
            }
        }

        // Sumamos 1 estilo nuevo de exploración para no encerrarte en un solo género
        List<String> estilos = new ArrayList<>(ESTILOS_EXPLORACION);
        Collections.shuffle(estilos);
        acumulados.addAll(buscarEnYouTubeApi(estilos.get(0), Categoria.MIX_URBANO, 2, "Nuevo estilo"));

        if (acumulados.isEmpty()) {
            acumulados.addAll(buscarEnYouTubeApi(QUERIES_API.get(objetivo), objetivo, 6, "Recomendado"));
        }

        Collections.shuffle(acumulados);
        return acumulados;
    }

    List<String> buscarArtistasSimilaresDeezer(String nombreArtista) {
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
                    .uri("/artist/{id}/related?limit=10", artistId)
                    .retrieve()
                    .body(DeezerArtistSearch.class);
            if (related == null || related.data() == null) {
                return List.of();
            }

            return related.data().stream().map(DeezerArtist::name).toList();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<TrackEntity> buscarEnYouTubeApi(String query, Categoria objetivo, int maxResults, String etiqueta) {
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
                if (titulo.toLowerCase().contains("#shorts")) continue;

                String canal = limpiarHtml(item.snippet().channelTitle());
                String artista = extraerArtistaDeTitulo(titulo, canal);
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
                String lower = titulo.toLowerCase();
                if (lower.contains("#shorts") || lower.contains("christmas") || lower.contains("holiday")) {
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

    static String extraerArtistaDeTitulo(String titulo, String fallback) {
        if (titulo != null && titulo.contains(" - ")) {
            String parte = titulo.split(" - ", 2)[0].trim();
            if (!parte.isBlank() && parte.length() <= 45) {
                return parte;
            }
        }
        return (fallback == null || fallback.isBlank()) ? "Varios" : fallback;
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

    private record DeezerArtistSearch(List<DeezerArtist> data) {}

    private record DeezerArtist(long id, String name) {}

    private record YouTubeSearchResponse(List<SearchItem> items) {}

    private record SearchItem(SearchId id, SearchSnippet snippet) {}

    private record SearchId(String videoId) {}

    private record SearchSnippet(String title, String channelTitle) {}
}
