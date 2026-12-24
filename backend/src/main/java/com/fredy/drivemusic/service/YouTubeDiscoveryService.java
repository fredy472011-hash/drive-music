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
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class YouTubeDiscoveryService {

    private record CanalFuente(String channelId, String nombre, Categoria categoria, String etiqueta) {}

    private static final List<CanalFuente> CANALES_CURADOS = List.of(
            // Autos
            new CanalFuente("UCUhFaUpnq31m6TNX2VKVSVA", "Carwow", Categoria.AUTOS, "Supercars"),
            new CanalFuente("UCL6JmiMXKoXS6bpP1D3bk8g", "Donut Media", Categoria.AUTOS, "Cultura Motor"),
            new CanalFuente("UC9DXAsBD4-ITVuvpd68401Q", "AutoTopNL / Motor", Categoria.AUTOS, "Onboard / Velocidad"),
            // Música
            new CanalFuente("UCSJ4gkVC6NrvII8umztf0Ow", "Lofi Girl", Categoria.MUSICA, "Focus / Chill"),
            new CanalFuente("UC_aEa8K-EOJ3D6gOs7HcyNg", "NoCopyrightSounds", Categoria.MUSICA, "Electrónica"),
            new CanalFuente("UC5nc_ZtjKW1htCVZVRxlQAQ", "MrSuicideSheep", Categoria.MUSICA, "Melódico"),
            new CanalFuente("UCJ6td3C9QlPO9O_J5dF4ZzA", "Monstercat Uncaged", Categoria.MUSICA, "Energía"),
            // Autosuperación
            new CanalFuente("UC3tWHKc-RcOeVlGyZQxtppQ", "Motiversity", Categoria.AUTOSUPERACION, "Motivación"),
            new CanalFuente("UCAuUUnT6oDeKwE6v1NGQxug", "TED", Categoria.AUTOSUPERACION, "Charlas"),
            new CanalFuente("UCoOae5nYA7VqaXzerajD0lg", "Ali Abdaal", Categoria.AUTOSUPERACION, "Hábitos / Enfoque")
    );

    private static final Map<Categoria, String> QUERIES_API = Map.of(
            Categoria.AUTOS, "supercar night drive 4k cinematic OR porsche gt3",
            Categoria.MUSICA, "synthwave night drive mix OR electronic workout music",
            Categoria.AUTOSUPERACION, "disciplina motivacion habitos autosuperacion"
    );

    private final RestClient youtubeWebClient;
    private final RestClient youtubeApiClient;
    private final String apiKey;

    public YouTubeDiscoveryService(@Value("${app.youtube.api-key:}") String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.youtubeWebClient = RestClient.builder()
                .baseUrl("https://www.youtube.com")
                .build();
        this.youtubeApiClient = RestClient.builder()
                .baseUrl("https://www.googleapis.com/youtube/v3")
                .build();
    }

    public boolean apiActiva() {
        return !apiKey.isEmpty();
    }

    public record ResultadoDescubrimiento(List<TrackEntity> candidatos, String fuente) {}

    public ResultadoDescubrimiento descubrir(Categoria categoriaPreferida, String consultaUsuario) {
        if (apiActiva()) {
            List<TrackEntity> desdeApi = buscarConDataApi(categoriaPreferida, consultaUsuario);
            if (!desdeApi.isEmpty()) {
                return new ResultadoDescubrimiento(desdeApi, "YouTube Data API v3");
            }
        }
        List<TrackEntity> desdeRss = leerCanalesRss(categoriaPreferida);
        return new ResultadoDescubrimiento(desdeRss, "Feeds oficiales de YouTube");
    }

    private List<TrackEntity> buscarConDataApi(Categoria categoria, String consultaUsuario) {
        Categoria objetivo = categoria != null ? categoria : Categoria.MUSICA;
        String query = (consultaUsuario != null && !consultaUsuario.isBlank())
                ? consultaUsuario.trim()
                : QUERIES_API.get(objetivo);

        try {
            YouTubeSearchResponse resp = youtubeApiClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search")
                            .queryParam("part", "snippet")
                            .queryParam("type", "video")
                            .queryParam("videoEmbeddable", "true")
                            .queryParam("maxResults", 10)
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
                lista.add(new TrackEntity(
                        "yt-" + UUID.randomUUID().toString().substring(0, 8),
                        item.id().videoId(),
                        limitarTexto(item.snippet().title(), 200),
                        limitarTexto(item.snippet().channelTitle(), 100),
                        objetivo,
                        "YouTube API",
                        12,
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
        Collections.shuffle(canales);

        List<TrackEntity> candidatos = new ArrayList<>();
        // Leemos hasta 4 canales por clic para mantener la respuesta rápida (< 2s)
        int limiteCanales = Math.min(4, canales.size());
        for (int i = 0; i < limiteCanales; i++) {
            CanalFuente canal = canales.get(i);
            candidatos.addAll(leerFeedDeCanal(canal));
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
            int maxPorCanal = Math.min(6, entries.getLength());
            for (int i = 0; i < maxPorCanal; i++) {
                Element entry = (Element) entries.item(i);
                String videoId = textoTag(entry, "yt:videoId");
                String titulo = textoTag(entry, "title");
                if (videoId == null || titulo == null) continue;
                // Evitamos Shorts verticales para privilegiar música/videos completos
                if (titulo.toLowerCase().contains("#shorts")) continue;

                resultado.add(new TrackEntity(
                        "rss-" + UUID.randomUUID().toString().substring(0, 8),
                        videoId,
                        limitarTexto(titulo, 200),
                        canal.nombre(),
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

    private String textoTag(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) return null;
        return nodes.item(0).getTextContent().trim();
    }

    private String limitarTexto(String texto, int max) {
        if (texto == null) return "";
        return texto.length() <= max ? texto : texto.substring(0, max - 3) + "...";
    }

    private record YouTubeSearchResponse(List<SearchItem> items) {}

    private record SearchItem(SearchId id, SearchSnippet snippet) {}

    private record SearchId(String videoId) {}

    private record SearchSnippet(String title, String channelTitle) {}
}
