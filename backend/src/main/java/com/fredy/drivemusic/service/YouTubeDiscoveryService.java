package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.TrackEntity;
import com.fredy.drivemusic.model.Categoria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class YouTubeDiscoveryService {

    public record ArtistaSemilla(String nombre, Categoria categoria) {}

    private record CanalFuente(String channelId, String artistaPorDefecto, Categoria categoria, String etiqueta) {}

    private static final List<CanalFuente> CANALES_CURADOS = List.of(
            new CanalFuente("UCjRkBjbbkXF4jQf9DJkKk7Q", "SVRGE", Categoria.DARK_PHONK, "Phonk / Bass"),
            new CanalFuente("UC_aEa8K-EOJ3D6gOs7HcyNg", "NoCopyrightSounds", Categoria.PHONK_HOUSE, "Electrónica / Energía"),
            new CanalFuente("UCJ6td3C9QlPO9O_J5dF4ZzA", "Monstercat", Categoria.DRIFT_PHONK, "Bass / Drift"),
            new CanalFuente("UC5nc_ZtjKW1htCVZVRxlQAQ", "MrSuicideSheep", Categoria.SYNTH_PHONK, "Night Drive"),
            new CanalFuente("UCSJ4gkVC6NrvII8umztf0Ow", "Lofi Girl", Categoria.SYNTH_PHONK, "Synthwave / Chill")
    );

    private static final Map<Categoria, String> QUERIES_API = Map.of(
            Categoria.DRIFT_PHONK, "drift phonk car music official",
            Categoria.PHONK_HOUSE, "phonk house bass music official",
            Categoria.DARK_PHONK, "dark phonk aggressive bass official",
            Categoria.SYNTH_PHONK, "synthwave retrowave night drive official",
            Categoria.MIX_URBANO, "reggaeton urbano latino hip hop official video",
            Categoria.POP, "pop hits official music video"
    );

    private static final List<String> PALABRAS_BLOQUEADAS = List.of(
            "#shorts", "1 hour", "2 hours", "3 hours", "10 hours",
            "full album", "greatest hits mix", "audio jukebox", "jukebox", "nonstop", "top 20 songs", "top 50",
            "reaction", "tutorial", "karaoke", "type beat",
            "christmas", "xmas", "navidad", "villancico", "holiday",
            "santa claus", "kissing santa", "first noel", "first noël", "jingle bells", "silent night",
            "frosty the snowman", "do you hear what i hear",
            "fancam", "live @", "(live)", "[live]", "live from ", "live performance",
            "on stage", "full concert", "award show", "rehearsal", "interview",
            "teaser", "trailer", "start studying", "fireplace"
    );

    private static final List<String> ARTISTAS_URBANOS_CONOCIDOS = List.of(
            "bad bunny", "feid", "karol g", "daddy yankee", "ozuna", "rauw alejandro",
            "j balvin", "maluma", "anuel", "myke towers", "arcangel", "don omar",
            "nicky jam", "peso pluma", "duki", "bizarrap", "quevedo", "young miko",
            "drake", "travis scott", "kendrick lamar", "future", "metro boomin",
            "50 cent", "eminem", "snoop dogg", "akon", "usher", "chris brown", "tyga"
    );

    private static final List<String> ARTISTAS_POP_CONOCIDOS = List.of(
            "michael jackson", "the weeknd", "dua lipa", "bruno mars", "lady gaga",
            "rihanna", "taylor swift", "justin timberlake", "ariana grande", "kehlani",
            "miguel", "sza", "frank ocean", "doja cat", "billie eilish", "coldplay",
            "maroon 5", "shakira", "adele", "ed sheeran", "post malone", "khalid", "ella mai",
            "britney spears", "madonna", "george michael", "prince", "janet jackson",
            "whitney houston", "eurythmics", "annie lennox", "cyndi lauper", "lionel richie",
            "phil collins", "a-ha", "depeche mode", "new order", "pet shop boys",
            "modern talking", "abril", "katy perry", "justin bieber", "selena gomez",
            "miley cyrus", "harry styles", "charlie puth", "shawn mendes", "camila cabello",
            "purple disco machine", "silk sonic", "earth, wind", "kool & the gang",
            "bee gees", "abba", "queen", "david guetta", "calvin harris", "avicii", "daft punk"
    );

    private static final List<String> ARTISTAS_SYNTH_CONOCIDOS = List.of(
            "kavinsky", "the midnight", "timecop1983", "fm-84", "gunship", "carpenter brut",
            "perturbator", "lazerhawk", "miami nights 1984", "home", "com truise",
            "trevor something", "mareux", "mr.kitty", "pastel ghost"
    );

    private static final List<String> ARTISTAS_PHONK_HOUSE_CONOCIDOS = List.of(
            "xzeez"
    );

    private static final List<String> ARTISTAS_PHONK_CONOCIDOS = List.of(
            "kordhell", "dvrst", "interworld", "hensonn", "kslv", "shadxwbxrn", "moondeity",
            "dxrk", "kaito shoma", "playaphonk", "pharmacist", "freddie dredd", "kute",
            "raizhell", "zxcursed", "ploua", "obilivion"
    );

    private static final Pattern VIDEO_RENDERER_SPLIT = Pattern.compile("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"");
    private static final Pattern PLAYLIST_PANEL_RENDERER_PATTERN = Pattern.compile("\"playlistPanelVideoRenderer\":\\{");
    private static final Pattern VIDEO_ID_ANY_PATTERN = Pattern.compile("\"videoId\":\"([A-Za-z0-9_-]{11})\"");
    private static final Pattern TITLE_RUN_PATTERN = Pattern.compile("\"title\":\\{\"runs\":\\[\\{\"text\":\"((?:\\\\.|[^\"\\\\])+)\"");
    private static final Pattern SHORT_BYLINE_RUN_PATTERN = Pattern.compile("\"shortBylineText\":\\{\"runs\":\\[\\{\"text\":\"((?:\\\\.|[^\"\\\\])+)\"");
    private static final Pattern LONG_BYLINE_RUN_PATTERN = Pattern.compile("\"longBylineText\":\\{\"runs\":\\[\\{\"text\":\"((?:\\\\.|[^\"\\\\])+)\"");
    private static final Pattern OWNER_PATTERN = Pattern.compile("\"(?:ownerText|longBylineText)\":\\{\"runs\":\\[\\{\"text\":\"((?:\\\\.|[^\"\\\\])+)\"");
    private static final Pattern RUN_TEXT_TIME_PATTERN = Pattern.compile("\"text\":\"([0-9]+:[0-9:]+)\"");
    private static final Pattern SIMPLE_TEXT_TIME_PATTERN = Pattern.compile("\"simpleText\":\"([0-9]+:[0-9:]+)\"");
    private static final Pattern SIMPLE_TEXT_ANY_PATTERN = Pattern.compile("\"simpleText\":\"((?:\\\\.|[^\"\\\\])+)\"");
    private static final Pattern SEPARADOR_TITULO_PATTERN = Pattern.compile("\\s[-–—]\\s");
    private static final Pattern REMIX_PRODUCTOR_DERECHA_PATTERN = Pattern.compile("(?i)^([A-Za-z0-9_.$& ]{2,26})\\s+Remix\\b");
    private static final Set<String> PALABRAS_REMIX_GENERICAS = Set.of(
            "official", "club", "extended", "radio", "original",
            "slowed", "bass", "tiktok", "vip"
    );
    private static final List<String> PALABRAS_BLOQUEADAS_POP_URBANO_MIX = List.of(
            "instrumental", "backing track", "acapella", "8d audio", "nightcore", "sped up"
    );

    private final RestClient youtubeWebClient;
    private final RestClient youtubeMusicClient;
    private final RestClient youtubeApiClient;
    private final RestClient deezerClient;
    private final GeminiCuratorService geminiCuratorService;
    private final String apiKey;
    private volatile Instant cuotaAgotadaHasta = Instant.EPOCH;

    @Autowired
    public YouTubeDiscoveryService(
            @Value("${app.youtube.api-key:}") String apiKey,
            GeminiCuratorService geminiCuratorService) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.geminiCuratorService = geminiCuratorService;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(6));

        this.youtubeWebClient = RestClient.builder()
                .baseUrl("https://www.youtube.com")
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build();
        this.youtubeMusicClient = RestClient.builder()
                .baseUrl("https://music.youtube.com")
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .defaultHeader("Origin", "https://music.youtube.com")
                .defaultHeader("Referer", "https://music.youtube.com/")
                .build();
        this.youtubeApiClient = RestClient.builder()
                .baseUrl("https://www.googleapis.com/youtube/v3")
                .requestFactory(factory)
                .build();
        this.deezerClient = RestClient.builder()
                .baseUrl("https://api.deezer.com")
                .requestFactory(factory)
                .build();
    }

    public boolean apiActiva() {
        return !apiKey.isEmpty();
    }

    public boolean iaActiva() {
        return geminiCuratorService != null && geminiCuratorService.iaActiva();
    }

    private boolean apiConCuotaDisponible() {
        return apiActiva() && Instant.now().isAfter(cuotaAgotadaHasta);
    }

    public record ResultadoDescubrimiento(List<TrackEntity> candidatos, String fuente) {}

    /**
     * Detecta el género musical real combinando diccionario de artistas, palabras clave y catálogo de Deezer.
     */
    public Categoria detectarCategoria(String artista, String titulo, Categoria sugerida) {
        Categoria clara = detectarCategoriaClara(artista, titulo, sugerida);
        if (clara != null) {
            return clara;
        }
        if (sugerida != null) {
            return sugerida;
        }

        String texto = normalizarBusqueda((artista == null ? "" : artista) + " " + (titulo == null ? "" : titulo));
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

    static Categoria detectarCategoriaClara(String artista, String titulo, Categoria sugerida) {
        String normArtista = normalizarBusqueda(artista);
        String normTitulo = normalizarBusqueda(titulo);
        String texto = normalizarBusqueda((artista == null ? "" : artista) + " " + (titulo == null ? "" : titulo));

        if (coincideListaArtistas(normArtista, normTitulo, ARTISTAS_PHONK_HOUSE_CONOCIDOS)
                || (" " + texto + " ").contains(" xzeez ")) {
            return Categoria.PHONK_HOUSE;
        }
        if (coincideListaArtistas(normArtista, normTitulo, ARTISTAS_URBANOS_CONOCIDOS)) {
            return Categoria.MIX_URBANO;
        }
        if (coincideListaArtistas(normArtista, normTitulo, ARTISTAS_SYNTH_CONOCIDOS)) {
            return Categoria.SYNTH_PHONK;
        }
        if (coincideListaArtistas(normArtista, normTitulo, ARTISTAS_POP_CONOCIDOS)) {
            return Categoria.POP;
        }
        if (coincideListaArtistas(normArtista, normTitulo, ARTISTAS_PHONK_CONOCIDOS)) {
            if (sugerida == Categoria.DRIFT_PHONK
                    || sugerida == Categoria.PHONK_HOUSE
                    || sugerida == Categoria.DARK_PHONK) {
                return sugerida;
            }
            return Categoria.DRIFT_PHONK;
        }

        if (texto.contains("dark phonk")) return Categoria.DARK_PHONK;
        if (texto.contains("phonk house")) return Categoria.PHONK_HOUSE;
        if (texto.contains("drift phonk")) return Categoria.DRIFT_PHONK;
        if (texto.contains("synthwave") || texto.contains("retrowave")) return Categoria.SYNTH_PHONK;
        if (texto.contains("reggaeton")) return Categoria.MIX_URBANO;

        return null;
    }

    private static boolean coincideListaArtistas(String normArtista, String normTitulo, List<String> artistas) {
        for (String entry : artistas) {
            String normEntry = normalizarBusqueda(entry);
            if (normEntry.isEmpty()) continue;
            if (!normArtista.isEmpty()
                    && (normArtista.equals(normEntry)
                    || (" " + normArtista + " ").contains(" " + normEntry + " "))) {
                return true;
            }
            if (!normTitulo.isEmpty()
                    && (normTitulo.equals(normEntry) || normTitulo.startsWith(normEntry + " "))) {
                return true;
            }
        }
        return false;
    }

    static Categoria detectarCategoriaPorPalabras(String texto) {
        if (texto == null) return null;
        String lower = normalizarBusqueda(texto);
        if (lower.contains("dark phonk")) return Categoria.DARK_PHONK;
        if (lower.contains("phonk house")) return Categoria.PHONK_HOUSE;
        if (lower.contains("phonk")) return Categoria.DRIFT_PHONK;
        if (lower.contains("synthwave") || lower.contains("retrowave")
                || lower.contains("lofi") || lower.contains("vaporwave")
                || lower.contains("chillwave")) {
            return Categoria.SYNTH_PHONK;
        }
        if (lower.contains("reggaeton") || lower.contains("urbano") || lower.contains("perreo")
                || lower.contains("trap") || lower.contains("hip hop") || lower.contains("hip-hop")
                || lower.contains("rap") || lower.contains("r&b") || lower.contains("dembow")
                || lower.contains("drill")) {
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
            String query = limpiarParaBusqueda((artista == null ? "" : artista) + " " + limpiarTituloParaBusqueda(titulo));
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
            case 116, 165, 197, 144, 129, 75 -> Categoria.MIX_URBANO;
            case 106, 107 -> Categoria.SYNTH_PHONK;
            default -> null;
        };
    }

    public ResultadoDescubrimiento descubrir(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario) {
        return descubrirContextual(filtroExplicito, semillas, consultaUsuario, null, null, List.of());
    }

    /**
     * Motor principal de búsqueda y descubrimiento contextual (YouTube API v3 + InnerTube sin cuota + Deezer + Gemini IA).
     */
    public ResultadoDescubrimiento descubrirContextual(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario,
            String artistaActual,
            String tituloActual,
            List<String> artistasFavoritos) {
        return descubrirContextual(filtroExplicito, semillas, consultaUsuario, artistaActual, tituloActual, artistasFavoritos, List.of());
    }

    public ResultadoDescubrimiento descubrirContextual(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario,
            String artistaActual,
            String tituloActual,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas) {
        return descubrirContextual(
                filtroExplicito,
                semillas,
                consultaUsuario,
                artistaActual,
                tituloActual,
                artistasFavoritos,
                ultimasCancionesFavoritas,
                List.of()
        );
    }

    public ResultadoDescubrimiento descubrirContextual(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario,
            String artistaActual,
            String tituloActual,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas,
            List<String> topCancionesEscuchadas) {
        return descubrirContextual(
                filtroExplicito,
                semillas,
                consultaUsuario,
                artistaActual,
                tituloActual,
                artistasFavoritos,
                ultimasCancionesFavoritas,
                topCancionesEscuchadas,
                List.of()
        );
    }

    public ResultadoDescubrimiento descubrirContextual(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario,
            String artistaActual,
            String tituloActual,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas,
            List<String> topCancionesEscuchadas,
            List<String> cancionesYArtistasEvitar) {
        return descubrirContextual(
                filtroExplicito,
                semillas,
                consultaUsuario,
                artistaActual,
                tituloActual,
                null,
                null,
                null,
                artistasFavoritos,
                ultimasCancionesFavoritas,
                topCancionesEscuchadas,
                cancionesYArtistasEvitar
        );
    }

    public ResultadoDescubrimiento descubrirContextual(
            Categoria filtroExplicito,
            List<ArtistaSemilla> semillas,
            String consultaUsuario,
            String artistaActual,
            String tituloActual,
            String youtubeIdActual,
            String youtubeIdAnclaUsuario,
            String artistaAnclaUsuario,
            List<String> artistasFavoritos,
            List<String> ultimasCancionesFavoritas,
            List<String> topCancionesEscuchadas,
            List<String> cancionesYArtistasEvitar) {

        boolean esBusqueda = consultaUsuario != null && !consultaUsuario.isBlank();
        if (esBusqueda) {
            return ejecutarBusquedaExacta(consultaUsuario.trim(), filtroExplicito);
        }

        List<TrackEntity> acumulados = new ArrayList<>();
        Set<String> youtubeIdsVistos = new LinkedHashSet<>();
        Set<String> clavesAcumuladas = new LinkedHashSet<>();
        String fuente = "Deezer + YouTube";

        Categoria estiloObjetivo = filtroExplicito;
        if (estiloObjetivo == null && semillas != null && !semillas.isEmpty()) {
            estiloObjetivo = semillas.get(0).categoria();
        }
        if (estiloObjetivo == null) {
            estiloObjetivo = Categoria.POP;
        }

        Set<String> clavesEvitar = new LinkedHashSet<>();
        if (cancionesYArtistasEvitar != null) {
            for (String item : cancionesYArtistasEvitar) {
                if (item == null || item.isBlank()) continue;
                String[] partes = item.split(" - ", 2);
                String art = partes.length == 2 ? partes[0] : "";
                String tit = partes.length == 2 ? partes[1] : item;
                clavesEvitar.add(claveCancionNormalizada(art, tit));
            }
        }

        // Motor 1: Co-visitación + Audio Embeddings reales de YouTube Music (Automix RDAMVM, sin cuota de API)
        int countYoutubeMix = 0;
        if (youtubeIdActual != null && !youtubeIdActual.isBlank()) {
            List<TrackEntity> mixActual = obtenerRadioAutomixYouTubeMusic(
                    youtubeIdActual, artistaActual, estiloObjetivo, 12
            );
            for (TrackEntity m : mixActual) {
                String claveM = claveCancionNormalizada(m.getArtista(), m.getTitulo());
                if (clavesEvitar.contains(claveM)) continue;
                if (clavesAcumuladas.contains(claveM)) continue;
                if (youtubeIdsVistos.add(m.getYoutubeId())) {
                    clavesAcumuladas.add(claveM);
                    acumulados.add(m);
                    countYoutubeMix++;
                }
            }
        }
        if (youtubeIdAnclaUsuario != null
                && !youtubeIdAnclaUsuario.isBlank()
                && !youtubeIdAnclaUsuario.equals(youtubeIdActual)) {
            List<TrackEntity> mixAncla = obtenerRadioAutomixYouTubeMusic(
                    youtubeIdAnclaUsuario, artistaAnclaUsuario, estiloObjetivo, 6
            );
            for (TrackEntity m : mixAncla) {
                String claveM = claveCancionNormalizada(m.getArtista(), m.getTitulo());
                if (clavesEvitar.contains(claveM)) continue;
                if (clavesAcumuladas.contains(claveM)) continue;
                if (youtubeIdsVistos.add(m.getYoutubeId())) {
                    clavesAcumuladas.add(claveM);
                    acumulados.add(m);
                    countYoutubeMix++;
                }
            }
        }

        // Motor 2: Curaduría semántica y acústica de Gemini IA
        int countGemini = 0;
        if (iaActiva() && artistaActual != null && !artistaActual.isBlank()) {
            List<GeminiCuratorService.SugerenciaIa> sugerenciasIa = geminiCuratorService.curarParaCancionActual(
                    artistaActual,
                    tituloActual == null ? "" : tituloActual,
                    estiloObjetivo,
                    artistasFavoritos,
                    ultimasCancionesFavoritas,
                    topCancionesEscuchadas,
                    cancionesYArtistasEvitar
            );
            for (GeminiCuratorService.SugerenciaIa sug : sugerenciasIa) {
                String claveSug = claveCancionNormalizada(sug.artista(), sug.cancion());
                if (clavesEvitar.contains(claveSug) || clavesAcumuladas.contains(claveSug)) {
                    continue;
                }
                String q = sug.artista() + " - " + sug.cancion() + " official";
                List<TrackEntity> hallados = buscarEnYouTubeInnerTube(
                        q,
                        estiloObjetivo,
                        4,
                        "Gemini IA · " + limitarTexto(sug.motivo(), 34),
                        sug.artista()
                );
                for (TrackEntity h : hallados) {
                    if (h.getCategoria() != estiloObjetivo) {
                        continue;
                    }
                    String claveH = claveCancionNormalizada(h.getArtista(), h.getTitulo());
                    if (clavesEvitar.contains(claveH) || clavesAcumuladas.contains(claveH)) {
                        continue;
                    }
                    if (!coincideConBusqueda(h.getTitulo(), h.getCanal(), h.getCanal(), sug.artista())) {
                        continue;
                    }
                    if (!coincideConBusqueda(h.getTitulo(), h.getCanal(), h.getCanal(), sug.cancion())) {
                        continue;
                    }
                    if (youtubeIdsVistos.add(h.getYoutubeId())) {
                        clavesAcumuladas.add(claveH);
                        acumulados.add(h);
                        countGemini++;
                        break;
                    }
                }
            }
        }

        // Motor 3: Deezer / InnerTube / Respaldo (solo si Motor 1 + Motor 2 obtuvieron < 8 candidatos)
        if (acumulados.size() < 8) {
            List<ArtistaSemilla> seleccion = new ArrayList<>();
            if (semillas != null && !semillas.isEmpty()) {
                Categoria catFija = estiloObjetivo;
                List<ArtistaSemilla> delMismoEstilo = semillas.stream()
                        .filter(s -> s.categoria() == catFija)
                        .toList();
                List<ArtistaSemilla> fuenteSemillas = !delMismoEstilo.isEmpty() ? delMismoEstilo : semillas;
                seleccion.add(fuenteSemillas.get(0));
            }

            Set<String> artistasConsultados = new LinkedHashSet<>();
            for (int idx = 0; idx < seleccion.size(); idx++) {
                ArtistaSemilla semilla = seleccion.get(idx);
                Categoria catSemilla = filtroExplicito != null ? filtroExplicito : semilla.categoria();

                if (idx == 0) {
                    List<String> hitsPropios = obtenerTopTitulosArtistaPorNombreDeezer(semilla.nombre(), 4);
                    int propiosAgregados = 0;
                    for (String hit : hitsPropios) {
                        if (tituloActual != null && normalizarBusqueda(tituloActual).contains(normalizarBusqueda(hit))) {
                            continue;
                        }
                        List<TrackEntity> propios = buscarEnYouTubeConRespaldo(
                                semilla.nombre() + " - " + hit + " official",
                                catSemilla,
                                3,
                                "Más de " + semilla.nombre(),
                                semilla.nombre()
                        );
                        for (TrackEntity p : propios) {
                            if (!coincideConBusqueda(p.getTitulo(), p.getCanal(), p.getCanal(), semilla.nombre())) {
                                continue;
                            }
                            String claveP = claveCancionNormalizada(p.getArtista(), p.getTitulo());
                            if (!clavesEvitar.contains(claveP)
                                    && !clavesAcumuladas.contains(claveP)
                                    && youtubeIdsVistos.add(p.getYoutubeId())) {
                                clavesAcumuladas.add(claveP);
                                acumulados.add(p);
                                propiosAgregados++;
                                break;
                            }
                        }
                        if (propiosAgregados >= 2) break;
                    }
                }

                if (acumulados.size() >= 8) {
                    break;
                }

                List<DeezerArtist> relacionados = new ArrayList<>(buscarArtistasSimilaresDeezerObj(semilla.nombre()));
                Collections.shuffle(relacionados);
                int metaRelacionados = 10;
                int tomados = 0;
                for (DeezerArtist rel : relacionados) {
                    if (!artistasConsultados.add(rel.name().toLowerCase(Locale.ROOT))) continue;

                    String hit = obtenerTopTituloDeezer(rel.id());
                    if (hit != null && esVideoNoDeseado(hit)) continue;
                    String query = (hit != null && !hit.isBlank())
                            ? rel.name() + " - " + hit + " official"
                            : rel.name() + " official video";

                    Categoria catDetectada = detectarCategoria(rel.name(), hit == null ? "" : hit, null);
                    Categoria catFinal = (filtroExplicito != null) ? filtroExplicito : catSemilla;
                    if (catDetectada != null && !esEstiloCompatible(catSemilla, catDetectada)) {
                        continue;
                    }

                    List<TrackEntity> hallados = buscarEnYouTubeConRespaldo(
                            query,
                            catFinal,
                            3,
                            "Porque escuchás " + semilla.nombre(),
                            rel.name()
                    );
                    for (TrackEntity h : hallados) {
                        if (!coincideConBusqueda(h.getTitulo(), h.getCanal(), h.getCanal(), rel.name())) {
                            continue;
                        }
                        String claveH = claveCancionNormalizada(h.getArtista(), h.getTitulo());
                        if (!clavesEvitar.contains(claveH)
                                && !clavesAcumuladas.contains(claveH)
                                && youtubeIdsVistos.add(h.getYoutubeId())) {
                            clavesAcumuladas.add(claveH);
                            acumulados.add(h);
                            tomados++;
                            break;
                        }
                    }
                    if (tomados >= metaRelacionados) break;
                }
            }

            if (acumulados.size() < 12) {
                String queryEstilo = QUERIES_API.getOrDefault(estiloObjetivo, "pop hits official music video");
                List<TrackEntity> respaldoEstilo = buscarEnYouTubeConRespaldo(
                        queryEstilo,
                        estiloObjetivo,
                        12,
                        "Recomendado",
                        null
                );
                for (TrackEntity r : respaldoEstilo) {
                    String claveR = claveCancionNormalizada(r.getArtista(), r.getTitulo());
                    if (!clavesEvitar.contains(claveR)
                            && !clavesAcumuladas.contains(claveR)
                            && youtubeIdsVistos.add(r.getYoutubeId())) {
                        clavesAcumuladas.add(claveR);
                        acumulados.add(r);
                    }
                }
            }
        }

        if (countYoutubeMix > 0 && countGemini > 0) {
            fuente = "YouTube Music Mix + Gemini IA";
        } else if (countYoutubeMix > 0) {
            fuente = "YouTube Music Mix";
        } else if (countGemini > 0) {
            fuente = "Gemini IA + YouTube";
        }

        if (!acumulados.isEmpty()) {
            return new ResultadoDescubrimiento(acumulados, fuente);
        }

        List<TrackEntity> desdeRss = leerCanalesRss(estiloObjetivo);
        return new ResultadoDescubrimiento(desdeRss, "Canales de música");
    }

    /**
     * Consulta la radio Automix real (RDAMVM) de YouTube Music sin consumir cuota de API v3.
     */
    public List<TrackEntity> obtenerRadioAutomixYouTubeMusic(
            String youtubeIdSemilla,
            String artistaSemilla,
            Categoria estiloObjetivo,
            int maxResultados) {
        if (youtubeIdSemilla == null || youtubeIdSemilla.isBlank() || maxResultados <= 0) {
            return List.of();
        }
        String idLimpio = youtubeIdSemilla.trim().replaceAll("[^A-Za-z0-9_-]", "");
        if (idLimpio.isEmpty()) {
            return List.of();
        }
        try {
            String payload = """
                    {"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20260101.01.00","hl":"en","gl":"US"}},"videoId":"%s","playlistId":"RDAMVM%s","isAudioOnly":true}
                    """.formatted(idLimpio, idLimpio);

            String rawJson = youtubeMusicClient.post()
                    .uri("/youtubei/v1/next?prettyPrint=false")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            return parsearRespuestaYouTubeMusicNext(rawJson, idLimpio, artistaSemilla, estiloObjetivo, maxResultados);
        } catch (Exception ex) {
            return List.of();
        }
    }

    public List<TrackEntity> parsearRespuestaYouTubeMusicNext(
            String json,
            String youtubeIdSemilla,
            String artistaSemilla,
            Categoria estiloObjetivo,
            int maxResultados) {
        if (json == null || json.isBlank() || maxResultados <= 0) {
            return List.of();
        }

        Matcher rendererMatcher = PLAYLIST_PANEL_RENDERER_PATTERN.matcher(json);
        List<Integer> inicios = new ArrayList<>();
        while (rendererMatcher.find()) {
            inicios.add(rendererMatcher.start());
        }
        if (inicios.isEmpty()) {
            return List.of();
        }

        String normArtistaSemillaPrincipal = normalizarBusqueda(extraerArtistaPrincipal(artistaSemilla));
        List<TrackEntity> resultados = new ArrayList<>();
        Set<String> idsUnicos = new LinkedHashSet<>();

        for (int i = 0; i < inicios.size() && resultados.size() < maxResultados; i++) {
            int inicio = inicios.get(i);
            int fin = (i + 1 < inicios.size())
                    ? Math.min(inicios.get(i + 1), inicio + 9000)
                    : Math.min(json.length(), inicio + 9000);
            String bloque = json.substring(inicio, fin);

            String videoId = extraerPrimerGrupo(VIDEO_ID_ANY_PATTERN, bloque);
            if (videoId == null || videoId.equals(youtubeIdSemilla) || !idsUnicos.add(videoId)) {
                continue;
            }

            String rawTitleEscaped = extraerPrimerGrupo(TITLE_RUN_PATTERN, bloque);
            if (rawTitleEscaped == null) {
                int idxTitle = bloque.indexOf("\"title\":");
                if (idxTitle >= 0) {
                    String subTitle = bloque.substring(idxTitle, Math.min(bloque.length(), idxTitle + 400));
                    rawTitleEscaped = extraerPrimerGrupo(SIMPLE_TEXT_ANY_PATTERN, subTitle);
                }
            }
            if (rawTitleEscaped == null) {
                continue;
            }
            String rawTitle = limpiarHtml(desescaparJson(rawTitleEscaped)).trim();
            if (rawTitle.isBlank()) {
                continue;
            }

            String rawBylineEscaped = extraerPrimerGrupo(SHORT_BYLINE_RUN_PATTERN, bloque);
            if (rawBylineEscaped == null) {
                rawBylineEscaped = extraerPrimerGrupo(LONG_BYLINE_RUN_PATTERN, bloque);
            }
            String bylineArtist = rawBylineEscaped != null
                    ? limpiarNombreCanalOArtista(limpiarHtml(desescaparJson(rawBylineEscaped)))
                    : extraerArtistaDeTitulo(rawTitle, "Varios");

            String duracionTexto = null;
            int idxLength = bloque.indexOf("\"lengthText\":");
            if (idxLength >= 0) {
                String subLength = bloque.substring(idxLength, Math.min(bloque.length(), idxLength + 320));
                duracionTexto = extraerPrimerGrupo(RUN_TEXT_TIME_PATTERN, subLength);
                if (duracionTexto == null) {
                    duracionTexto = extraerPrimerGrupo(SIMPLE_TEXT_TIME_PATTERN, subLength);
                }
            }
            if (duracionTexto == null) {
                continue;
            }
            int duracionSeg = parsearDuracionSegundos(duracionTexto);
            if (duracionSeg < 50 || duracionSeg > 660) {
                continue;
            }

            if (contienePalabrasBloqueadas(rawTitle + " " + bylineArtist)) {
                continue;
            }
            if (estiloObjetivo == Categoria.POP || estiloObjetivo == Categoria.MIX_URBANO) {
                String lowerTitle = rawTitle.toLowerCase(Locale.ROOT);
                boolean esVersionNoDeseada = false;
                for (String palabra : PALABRAS_BLOQUEADAS_POP_URBANO_MIX) {
                    if (lowerTitle.contains(palabra)) {
                        esVersionNoDeseada = true;
                        break;
                    }
                }
                if (esVersionNoDeseada) {
                    continue;
                }
            }

            String normTitle = normalizarBusqueda(rawTitle);
            String normByline = normalizarBusqueda(bylineArtist);
            String tituloFinal = (!normByline.isEmpty()
                    && !"varios".equals(normByline)
                    && !normTitle.contains(normByline))
                    ? bylineArtist + " - " + rawTitle
                    : rawTitle;

            Categoria catReal = detectarCategoria(bylineArtist, tituloFinal, estiloObjetivo);
            if (!esEstiloCompatibleMix(catReal, estiloObjetivo)) {
                continue;
            }

            int orden = resultados.size();
            int puntajeBase;
            if (bloque.contains("B views\"")) {
                puntajeBase = 18;
            } else if (bloque.contains("M views\"")) {
                puntajeBase = 17;
            } else {
                puntajeBase = Math.max(14, 16 - (orden / 8));
            }

            String etiqueta;
            if (artistaSemilla != null && !artistaSemilla.isBlank()) {
                String normBylinePrincipal = normalizarBusqueda(extraerArtistaPrincipal(bylineArtist));
                if (!normArtistaSemillaPrincipal.isEmpty()
                        && (normByline.equals(normArtistaSemillaPrincipal)
                        || normBylinePrincipal.equals(normArtistaSemillaPrincipal))) {
                    etiqueta = "YouTube Mix · Más de " + artistaSemilla.trim();
                } else {
                    etiqueta = "YouTube Mix · Afín a " + artistaSemilla.trim();
                }
            } else {
                etiqueta = "YouTube Mix · Radio automática";
            }

            resultados.add(new TrackEntity(
                    "yt-" + UUID.randomUUID().toString().substring(0, 8),
                    videoId,
                    limitarTextoStatic(tituloFinal, 200),
                    limitarTextoStatic(bylineArtist, 100),
                    limitarTextoStatic(bylineArtist, 100),
                    catReal,
                    limitarTextoStatic(etiqueta, 50),
                    puntajeBase,
                    "YOUTUBE_MIX"
            ));
        }

        return resultados;
    }

    static boolean esEstiloCompatibleMix(Categoria catReal, Categoria estiloObjetivo) {
        if (estiloObjetivo == null) {
            return true;
        }
        if (catReal == estiloObjetivo) {
            return true;
        }
        return esFamiliaNocturna(catReal) && esFamiliaNocturna(estiloObjetivo);
    }

    static boolean esFamiliaNocturna(Categoria cat) {
        return cat == Categoria.SYNTH_PHONK
                || cat == Categoria.DRIFT_PHONK
                || cat == Categoria.PHONK_HOUSE
                || cat == Categoria.DARK_PHONK;
    }

    private static boolean contienePalabrasBloqueadas(String texto) {
        if (texto == null) return true;
        String lower = texto.toLowerCase(Locale.ROOT);
        for (String palabra : PALABRAS_BLOQUEADAS) {
            if (lower.contains(palabra)) {
                return true;
            }
        }
        return false;
    }

    private static String extraerArtistaPrincipal(String artista) {
        if (artista == null || artista.isBlank()) return "";
        String artBase = limpiarNombreCanalOArtista(artista);
        String principal = artBase.replaceAll("(?i)(\\s*,|\\s+feat\\.?\\b|\\s+ft\\.?\\b|\\s+x\\s+|\\s*&|\\s+/\\s+).*$", "").trim();
        return principal.isEmpty() ? artBase : principal;
    }

    /**
     * Búsqueda exacta que JAMÁS cae en RSS aleatorio y funciona aunque YOUTUBE_API_KEY no tenga cuota.
     */
    private ResultadoDescubrimiento ejecutarBusquedaExacta(String consulta, Categoria filtroExplicito) {
        List<TrackEntity> resultados = new ArrayList<>();
        Set<String> youtubeIdsVistos = new LinkedHashSet<>();
        String fuente = apiConCuotaDisponible() ? "YouTube Data API v3" : "YouTube Directo";

        // 1. Si es una frase descriptiva (3+ palabras) y Gemini está activo, curar sugerencias con IA
        if (iaActiva() && consulta.split("\\s+").length >= 3) {
            List<GeminiCuratorService.SugerenciaIa> sugerencias = geminiCuratorService.interpretarBusquedaNatural(consulta);
            for (GeminiCuratorService.SugerenciaIa sug : sugerencias) {
                Categoria cat = filtroExplicito != null
                        ? filtroExplicito
                        : detectarCategoria(sug.artista(), sug.cancion(), null);
                List<TrackEntity> hallados = buscarEnYouTubeInnerTube(
                        sug.artista() + " - " + sug.cancion() + " official",
                        cat,
                        2,
                        "Gemini IA · Búsqueda",
                        sug.artista()
                );
                for (TrackEntity h : hallados) {
                    if (youtubeIdsVistos.add(h.getYoutubeId())) {
                        resultados.add(h);
                        break;
                    }
                }
            }
            if (!resultados.isEmpty()) {
                fuente = "Gemini IA + YouTube";
            }
        }

        // 2. Consultar Deezer para conocer el artista canónico y sus canciones reales (0 cuota, <150ms)
        String artistaCanonico = detectarArtistaCanonicoDeezer(consulta);
        Categoria catBase = filtroExplicito != null
                ? filtroExplicito
                : detectarCategoria(artistaCanonico != null ? artistaCanonico : consulta, consulta, null);

        // 3. Búsqueda directa en YouTube (API v3 con fallback inmediato a InnerTube JSON sin cuota)
        String queryYoutube = construirQueryMusical(consulta);
        boolean permiteMixLargo = normalizarBusqueda(consulta).contains("mix")
                || normalizarBusqueda(consulta).contains("radio")
                || normalizarBusqueda(consulta).contains("set");

        List<TrackEntity> crudos = new ArrayList<>();
        if (apiConCuotaDisponible()) {
            crudos.addAll(buscarEnYouTubeApi(queryYoutube, catBase, 14, "Búsqueda", null));
        }
        if (crudos.size() < 8) {
            fuente = resultados.isEmpty() ? "YouTube Directo" : fuente;
            crudos.addAll(buscarEnYouTubeInnerTube(queryYoutube, catBase, 16, "Búsqueda", null, permiteMixLargo));
        }

        for (TrackEntity t : crudos) {
            if (!youtubeIdsVistos.add(t.getYoutubeId())) continue;
            if (!coincideConBusqueda(t.getTitulo(), t.getArtista(), t.getCanal(), consulta)) {
                continue;
            }
            String artistaLimpio = (artistaCanonico != null
                    && normalizarBusqueda(t.getTitulo() + " " + t.getCanal()).contains(normalizarBusqueda(artistaCanonico)))
                    ? artistaCanonico
                    : limpiarNombreCanalOArtista(t.getArtista());

            Categoria catFinal = filtroExplicito != null
                    ? filtroExplicito
                    : (detectarCategoriaPorPalabras(artistaLimpio + " " + t.getTitulo()) != null
                            ? detectarCategoriaPorPalabras(artistaLimpio + " " + t.getTitulo())
                            : catBase);

            resultados.add(new TrackEntity(
                    t.getId(),
                    t.getYoutubeId(),
                    t.getTitulo(),
                    limitarTexto(artistaLimpio, 100),
                    t.getCanal(),
                    catFinal,
                    t.getEtiqueta(),
                    t.getPuntajeBase(),
                    t.getOrigen()
            ));
            if (resultados.size() >= 14) break;
        }

        return new ResultadoDescubrimiento(resultados, fuente);
    }

    /**
     * Importa los videos musicales con "Me gusta" de la cuenta real de YouTube del usuario autenticado (OAuth 2.0 youtube.readonly).
     */
    public List<TrackEntity> importarLikesDeCuentaYouTube(String oauthAccessToken) {
        if (oauthAccessToken == null || oauthAccessToken.isBlank()) {
            return List.of();
        }
        try {
            YouTubeVideosListResponse resp = youtubeApiClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/videos")
                            .queryParam("part", "snippet")
                            .queryParam("myRating", "like")
                            .queryParam("maxResults", 25)
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + oauthAccessToken)
                    .retrieve()
                    .body(YouTubeVideosListResponse.class);

            if (resp == null || resp.items() == null) {
                return List.of();
            }

            List<TrackEntity> importados = new ArrayList<>();
            for (LikedVideoItem item : resp.items()) {
                if (item.id() == null || item.snippet() == null) continue;
                // Filtramos categoría 10 (Music) de YouTube o videos claramente musicales que no sean shorts/compilados
                String catId = item.snippet().categoryId();
                String titulo = limpiarHtml(item.snippet().title());
                if (esVideoNoDeseado(titulo)) continue;
                if (catId != null && !"10".equals(catId) && !titulo.contains(" - ")) {
                    continue;
                }

                String canal = limpiarNombreCanalOArtista(limpiarHtml(item.snippet().channelTitle()));
                String artista = extraerArtistaDeTitulo(titulo, canal);
                Categoria categoria = detectarCategoria(artista, titulo, null);

                importados.add(new TrackEntity(
                        "ytlike-" + UUID.randomUUID().toString().substring(0, 8),
                        item.id(),
                        limitarTexto(titulo, 200),
                        limitarTexto(artista, 100),
                        limitarTexto(canal, 100),
                        categoria,
                        "Tu cuenta de YouTube",
                        16,
                        "YOUTUBE_OAUTH"
                ));
            }
            return importados;
        } catch (Exception ex) {
            return List.of();
        }
    }

    /**
     * Descubre hits reales del propio artista y artistas similares en Deezer buscándolos en YouTube (con fallback sin cuota).
     */
    public List<TrackEntity> descubrirSimilaresParaArtista(String artista, Categoria categoriaBase) {
        if (artista == null || artista.isBlank()) {
            return List.of();
        }
        Categoria base = categoriaBase != null ? categoriaBase : detectarCategoria(artista, "", null);
        List<TrackEntity> resultado = new ArrayList<>();
        Set<String> youtubeIds = new LinkedHashSet<>();

        // 1. Otros éxitos del mismo artista
        List<String> hitsPropios = obtenerTopTitulosArtistaPorNombreDeezer(artista, 3);
        for (String hit : hitsPropios) {
            List<TrackEntity> propios = buscarEnYouTubeConRespaldo(
                    artista + " - " + hit + " official",
                    base,
                    2,
                    "Más de " + artista,
                    artista
            );
            if (!propios.isEmpty() && youtubeIds.add(propios.get(0).getYoutubeId())) {
                resultado.add(propios.get(0));
            }
            if (resultado.size() >= 2) break;
        }

        // 2. Artistas similares reales en Deezer
        List<DeezerArtist> relacionados = new ArrayList<>(buscarArtistasSimilaresDeezerObj(artista));
        Collections.shuffle(relacionados);
        Set<String> artistasUsados = new LinkedHashSet<>();
        artistasUsados.add(artista.toLowerCase(Locale.ROOT));

        int limite = Math.min(4, relacionados.size());
        for (int i = 0; i < limite; i++) {
            DeezerArtist rel = relacionados.get(i);
            if (!artistasUsados.add(rel.name().toLowerCase(Locale.ROOT))) continue;

            String hit = obtenerTopTituloDeezer(rel.id());
            if (hit != null && esVideoNoDeseado(hit)) continue;
            String query = hit != null && !hit.isBlank()
                    ? rel.name() + " - " + hit + " official"
                    : rel.name() + " official audio";

            List<TrackEntity> hallados = buscarEnYouTubeConRespaldo(
                    query,
                    base,
                    2,
                    "Similar a " + artista,
                    rel.name()
            );
            if (!hallados.isEmpty() && youtubeIds.add(hallados.get(0).getYoutubeId())) {
                resultado.add(hallados.get(0));
            }
        }

        return resultado;
    }

    private List<TrackEntity> buscarEnYouTubeConRespaldo(
            String query,
            Categoria objetivo,
            int maxResults,
            String etiqueta,
            String artistaForzado) {
        if (apiConCuotaDisponible()) {
            List<TrackEntity> desdeApi = buscarEnYouTubeApi(query, objetivo, maxResults, etiqueta, artistaForzado);
            if (!desdeApi.isEmpty()) {
                return desdeApi;
            }
        }
        return buscarEnYouTubeInnerTube(query, objetivo, maxResults, etiqueta, artistaForzado);
    }

    List<TrackEntity> buscarEnYouTubeInnerTube(
            String query,
            Categoria objetivo,
            int maxResults,
            String etiqueta,
            String artistaForzado) {
        return buscarEnYouTubeInnerTube(query, objetivo, maxResults, etiqueta, artistaForzado, false);
    }

    /**
     * Búsqueda directa al endpoint JSON público de YouTube Web (/youtubei/v1/search) sin consumir cuota de API Key.
     */
    List<TrackEntity> buscarEnYouTubeInnerTube(
            String query,
            Categoria objetivo,
            int maxResults,
            String etiqueta,
            String artistaForzado,
            boolean permiteMixLargo) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        try {
            String escapedQuery = query.replace("\\", "\\\\").replace("\"", "\\\"");
            String payload = """
                    {"context":{"client":{"clientName":"WEB","clientVersion":"2.20241126.01.00","hl":"es","gl":"US"}},"query":"%s"}
                    """.formatted(escapedQuery);

            String rawJson = youtubeWebClient.post()
                    .uri("/youtubei/v1/search?prettyPrint=false")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            return parsearRespuestaInnerTube(rawJson, objetivo, maxResults, etiqueta, artistaForzado, permiteMixLargo);
        } catch (Exception ex) {
            return List.of();
        }
    }

    static List<TrackEntity> parsearRespuestaInnerTube(
            String rawJson,
            Categoria objetivo,
            int maxResults,
            String etiqueta,
            String artistaForzado,
            boolean permiteMixLargo) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }

        Matcher rendererMatcher = VIDEO_RENDERER_SPLIT.matcher(rawJson);
        List<int[]> posiciones = new ArrayList<>();
        List<String> videoIds = new ArrayList<>();

        while (rendererMatcher.find()) {
            posiciones.add(new int[]{rendererMatcher.start(), rendererMatcher.end()});
            videoIds.add(rendererMatcher.group(1));
        }

        List<TrackEntity> resultados = new ArrayList<>();
        Set<String> idsUnicos = new LinkedHashSet<>();

        for (int i = 0; i < posiciones.size() && resultados.size() < maxResults; i++) {
            String videoId = videoIds.get(i);
            if (!idsUnicos.add(videoId)) continue;

            int inicio = posiciones.get(i)[0];
            int fin = (i + 1 < posiciones.size())
                    ? Math.min(posiciones.get(i + 1)[0], inicio + 7000)
                    : Math.min(rawJson.length(), inicio + 7000);
            String bloque = rawJson.substring(inicio, fin);

            String tituloRaw = extraerPrimerGrupo(TITLE_RUN_PATTERN, bloque);
            if (tituloRaw == null) {
                int idxTitle = bloque.indexOf("\"title\":");
                if (idxTitle >= 0) {
                    String subTitle = bloque.substring(idxTitle, Math.min(bloque.length(), idxTitle + 350));
                    tituloRaw = extraerPrimerGrupo(SIMPLE_TEXT_ANY_PATTERN, subTitle);
                }
            }
            if (tituloRaw == null) continue;

            String titulo = limpiarHtml(desescaparJson(tituloRaw));
            if (esTituloNoDeseadoStatic(titulo, permiteMixLargo)) continue;

            String duracionTexto = null;
            int idxLength = bloque.indexOf("\"lengthText\":");
            if (idxLength >= 0) {
                String subLength = bloque.substring(idxLength, Math.min(bloque.length(), idxLength + 280));
                duracionTexto = extraerPrimerGrupo(SIMPLE_TEXT_TIME_PATTERN, subLength);
            }
            if (!permiteMixLargo) {
                // Sin duración suele ser transmisión en vivo 24/7 (ej. Lofi stream)
                if (duracionTexto == null) continue;
                int seg = parsearDuracionSegundos(duracionTexto);
                // Permite videoclips largos tipo Thriller (13:43 = 823s) pero descarta #shorts (<50s) y mixes (>16 min)
                if (seg > 0 && (seg < 50 || seg > 960)) {
                    continue;
                }
            }

            String canalRaw = extraerPrimerGrupo(OWNER_PATTERN, bloque);
            String canal = limpiarNombreCanalOArtista(limpiarHtml(desescaparJson(canalRaw == null ? "YouTube" : canalRaw)));
            String artista = (artistaForzado != null && !artistaForzado.isBlank())
                    ? artistaForzado.trim()
                    : extraerArtistaDeTitulo(titulo, canal);

            Categoria catDetectada = detectarCategoriaClara(artista, titulo, objetivo);
            Categoria catFinal = catDetectada != null ? catDetectada : (objetivo != null ? objetivo : Categoria.POP);

            resultados.add(new TrackEntity(
                    "yt-" + UUID.randomUUID().toString().substring(0, 8),
                    videoId,
                    limitarTextoStatic(titulo, 200),
                    limitarTextoStatic(artista, 100),
                    limitarTextoStatic(canal, 100),
                    catFinal,
                    limitarTextoStatic(etiqueta == null ? "Recomendado" : etiqueta, 48),
                    14,
                    "YOUTUBE_API"
            ));
        }

        return resultados;
    }

    static boolean coincideConBusqueda(String titulo, String artista, String canal, String consulta) {
        if (consulta == null || consulta.isBlank()) return true;
        String normConsulta = normalizarBusqueda(consulta);
        String fuente = normalizarBusqueda(
                (artista == null ? "" : artista) + " "
                        + (titulo == null ? "" : titulo) + " "
                        + (canal == null ? "" : canal)
        );
        if (fuente.contains(normConsulta)) {
            return true;
        }
        String[] tokens = normConsulta.split("\\s+");
        int significativos = 0;
        int hallados = 0;
        for (String tok : tokens) {
            if (tok.length() < 2) continue;
            significativos++;
            if (fuente.contains(tok)) {
                hallados++;
            }
        }
        if (significativos == 0) return true;
        if (significativos <= 2) return hallados == significativos;
        return hallados >= Math.ceil(significativos * 0.7);
    }

    public static String claveCancionNormalizada(String artista, String titulo) {
        String artBase = limpiarNombreCanalOArtista(artista == null ? "" : artista);
        String artPrincipal = artBase.replaceAll("(?i)(\\s*,|\\s+feat\\.?\\b|\\s+ft\\.?\\b|\\s+x\\s+|\\s*&|\\s+/\\s+).*$", "").trim();
        if (artPrincipal.isEmpty()) {
            artPrincipal = artBase;
        }
        String normArtista = normalizarBusqueda(artPrincipal);
        if (normArtista.isEmpty()) {
            normArtista = "varios";
        }

        String sinTildes = Normalizer.normalize(titulo == null ? "" : titulo, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        String limpio = sinTildes
                .replaceAll("(?i)[\\(\\[]\\s*(?:official[^\\)\\]]*|video\\s+oficial|audio\\s+oficial|lyric[^\\)\\]]*|lyrics|letra|clean(?:\\s+version)?|explicit(?:\\s+version)?|remaster(?:ed)?[^\\)\\]]*|hd|hq|4k|legendado[^\\)\\]]*|sub(?:titulado|\\.?\\s*espanol)?[^\\)\\]]*|visualizer|[^\\)\\]]*experience|[^\\)\\]]*session|[^\\)\\]]*performance|[^\\)\\]]*tik\\s*tok[^\\)\\]]*|from\\s+[^\\)\\]]*|feat\\.?\\s+[^\\)\\]]*|ft\\.?\\s+[^\\)\\]]*|with\\s+[^\\)\\]]*)\\s*[\\)\\]]", " ")
                .replaceAll("(?i)\\s+(?:feat\\.?|ft\\.?)\\s+.+$", "")
                .replaceAll("(?i)\\s+(?:official\\s+music\\s+video|official\\s+hd\\s+video|official\\s+video|official\\s+audio|video\\s+oficial|lyric\\s+video|lyrics)\\s*$", "")
                .replaceAll("\\s+", " ")
                .trim();

        int sepIdx = limpio.indexOf(" - ");
        if (sepIdx > 0) {
            String prefijo = normalizarBusqueda(limpio.substring(0, sepIdx));
            if (!"varios".equals(normArtista)
                    && (prefijo.equals(normArtista) || prefijo.startsWith(normArtista + " "))) {
                limpio = limpio.substring(sepIdx + 3).trim();
            }
        }

        String normTitulo = normalizarBusqueda(limpio);
        if (!"varios".equals(normArtista) && normTitulo.startsWith(normArtista + " ")) {
            String sinPrefijo = normTitulo.substring(normArtista.length() + 1).trim();
            if (!sinPrefijo.isEmpty()) {
                normTitulo = sinPrefijo;
            }
        }

        return normArtista + "::" + normTitulo;
    }

    public static String normalizarBusqueda(String texto) {
        if (texto == null || texto.isBlank()) return "";
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinTildes
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s&]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String construirQueryMusical(String consulta) {
        String lower = normalizarBusqueda(consulta);
        if (lower.contains("official") || lower.contains("video") || lower.contains("audio")
                || lower.contains("live") || lower.contains("remix") || lower.contains("lyrics")) {
            return consulta.trim();
        }
        return consulta.trim() + " official video";
    }

    private String detectarArtistaCanonicoDeezer(String consulta) {
        try {
            DeezerArtistSearch search = deezerClient.get()
                    .uri("/search/artist?q={q}&limit=1", consulta)
                    .retrieve()
                    .body(DeezerArtistSearch.class);
            if (search == null || search.data() == null || search.data().isEmpty()) {
                return null;
            }
            String candidato = search.data().get(0).name();
            if (candidato != null && normalizarBusqueda(consulta).contains(normalizarBusqueda(candidato))) {
                return candidato;
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }

    private List<String> obtenerTopTitulosArtistaPorNombreDeezer(String nombreArtista, int max) {
        try {
            DeezerArtistSearch search = deezerClient.get()
                    .uri("/search/artist?q={q}&limit=1", nombreArtista)
                    .retrieve()
                    .body(DeezerArtistSearch.class);
            if (search == null || search.data() == null || search.data().isEmpty()) {
                return List.of();
            }
            long artistId = search.data().get(0).id();
            DeezerTrackSearch top = deezerClient.get()
                    .uri("/artist/{id}/top?limit=10", artistId)
                    .retrieve()
                    .body(DeezerTrackSearch.class);
            if (top == null || top.data() == null || top.data().isEmpty()) {
                return List.of();
            }
            List<DeezerTrack> tracks = new ArrayList<>(top.data());
            Collections.shuffle(tracks);
            List<String> titulos = new ArrayList<>();
            for (DeezerTrack t : tracks) {
                if (t.title() != null && !t.title().isBlank() && !esVideoNoDeseado(t.title())) {
                    titulos.add(t.title());
                    if (titulos.size() >= max) break;
                }
            }
            return titulos;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private boolean esEstiloCompatible(Categoria base, Categoria candidato) {
        if (base == null || candidato == null) return true;
        if (base == candidato) return true;
        // Subgéneros Phonk entre sí son compatibles cuando falta catálogo exacto
        boolean basePhonk = base == Categoria.DRIFT_PHONK || base == Categoria.DARK_PHONK || base == Categoria.PHONK_HOUSE;
        boolean candPhonk = candidato == Categoria.DRIFT_PHONK || candidato == Categoria.DARK_PHONK || candidato == Categoria.PHONK_HOUSE;
        return basePhonk && candPhonk;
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
                    .uri("/artist/{id}/top?limit=8", artistId)
                    .retrieve()
                    .body(DeezerTrackSearch.class);
            if (top == null || top.data() == null || top.data().isEmpty()) {
                return null;
            }
            List<DeezerTrack> lista = new ArrayList<>(top.data());
            Collections.shuffle(lista);
            for (DeezerTrack t : lista) {
                if (t.title() != null && !esVideoNoDeseado(t.title())) {
                    return t.title();
                }
            }
            return null;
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

                String canal = limpiarNombreCanalOArtista(limpiarHtml(item.snippet().channelTitle()));
                String artista = (artistaForzado != null && !artistaForzado.isBlank())
                        ? artistaForzado.trim()
                        : extraerArtistaDeTitulo(titulo, canal);

                Categoria catDetectada = detectarCategoriaClara(artista, titulo, objetivo);
                Categoria catFinal = catDetectada != null ? catDetectada : objetivo;

                lista.add(new TrackEntity(
                        "yt-" + UUID.randomUUID().toString().substring(0, 8),
                        item.id().videoId(),
                        limitarTexto(titulo, 200),
                        limitarTexto(artista, 100),
                        limitarTexto(canal, 100),
                        catFinal,
                        limitarTexto(etiqueta, 48),
                        14,
                        "YOUTUBE_API"
                ));
            }
            return lista;
        } catch (HttpClientErrorException.Forbidden ex) {
            // 403 quotaExceeded: pausamos intentos a API v3 por 30 min para responder al instante con InnerTube
            cuotaAgotadaHasta = Instant.now().plus(Duration.ofMinutes(30));
            return List.of();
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
                if (esVideoNoDeseado(titulo)) {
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
        return esTituloNoDeseadoStatic(titulo, false);
    }

    private static boolean esTituloNoDeseadoStatic(String titulo, boolean permiteMixLargo) {
        if (titulo == null) return true;
        String lower = titulo.toLowerCase(Locale.ROOT);
        for (String palabra : PALABRAS_BLOQUEADAS) {
            if (permiteMixLargo && (palabra.contains("hour") || palabra.contains("mix") || palabra.contains("album"))) {
                continue;
            }
            if (lower.contains(palabra)) return true;
        }
        return false;
    }

    static String limpiarNombreCanalOArtista(String nombre) {
        if (nombre == null || nombre.isBlank()) return "Varios";
        String limpio = nombre.trim()
                .replaceAll("(?i)\\s*[-–—]\\s*Topic$", "")
                .replaceAll("(?i)Official\\s*Channel$", "")
                .replaceAll("(?i)(?<=.{3})VEVO$", "")
                .trim();
        return limpio.isBlank() ? nombre.trim() : limpio;
    }

    static String extraerArtistaDeTitulo(String titulo, String canalPorDefecto) {
        String canalLimpio = limpiarNombreCanalOArtista(canalPorDefecto);
        if (titulo != null && !titulo.isBlank()) {
            String[] partes = SEPARADOR_TITULO_PATTERN.split(titulo, 2);
            if (partes.length == 2) {
                String izquierda = limpiarNombreCanalOArtista(partes[0].trim());
                String derecha = partes[1].trim();

                Matcher remixMatcher = REMIX_PRODUCTOR_DERECHA_PATTERN.matcher(derecha);
                if (remixMatcher.find()) {
                    String candidato = limpiarNombreCanalOArtista(remixMatcher.group(1));
                    if (!esPrefijoRemixGenerico(candidato) && candidato.length() <= 45) {
                        return candidato;
                    }
                }

                if (canalLimpio != null
                        && canalLimpio.length() >= 3
                        && !"youtube".equalsIgnoreCase(canalLimpio)
                        && !"varios".equalsIgnoreCase(canalLimpio)
                        && contieneCanalComoRemixer(derecha, canalLimpio)) {
                    return canalLimpio;
                }

                if (!izquierda.isBlank() && izquierda.length() <= 45) {
                    return izquierda;
                }
            }
        }
        return (canalLimpio == null || canalLimpio.isBlank()) ? "Varios" : canalLimpio;
    }

    private static boolean esPrefijoRemixGenerico(String candidato) {
        if (candidato == null || candidato.isBlank() || "Varios".equals(candidato)) {
            return true;
        }
        String norm = normalizarBusqueda(candidato);
        if (norm.isEmpty() || PALABRAS_REMIX_GENERICAS.contains(norm)) {
            return true;
        }
        for (String token : norm.split("\\s+")) {
            if (PALABRAS_REMIX_GENERICAS.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contieneCanalComoRemixer(String derecha, String canalLimpio) {
        if (derecha == null || derecha.isBlank()) return false;
        Pattern patron = Pattern.compile("(?i)(?:^|[^\\p{L}\\p{N}])" + Pattern.quote(canalLimpio) + "\\s+remix\\b");
        return patron.matcher(derecha).find();
    }

    private static int parsearDuracionSegundos(String duracion) {
        if (duracion == null || duracion.isBlank()) return 0;
        String[] partes = duracion.trim().split(":");
        try {
            if (partes.length == 2) {
                return Integer.parseInt(partes[0]) * 60 + Integer.parseInt(partes[1]);
            }
            if (partes.length == 3) {
                return Integer.parseInt(partes[0]) * 3600
                        + Integer.parseInt(partes[1]) * 60
                        + Integer.parseInt(partes[2]);
            }
        } catch (NumberFormatException ignored) {
            return 0;
        }
        return 0;
    }

    private static String extraerPrimerGrupo(Pattern pattern, String texto) {
        Matcher m = pattern.matcher(texto);
        return m.find() ? m.group(1) : null;
    }

    private static String desescaparJson(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(++i);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'n' -> sb.append(' ');
                    case 'r', 't' -> sb.append(' ');
                    case 'u' -> {
                        if (i + 4 < raw.length()) {
                            String hex = raw.substring(i + 1, i + 5);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException e) {
                                sb.append("\\u").append(hex);
                                i += 4;
                            }
                        }
                    }
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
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
        return limitarTextoStatic(texto, max);
    }

    private static String limitarTextoStatic(String texto, int max) {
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

    private record YouTubeVideosListResponse(List<LikedVideoItem> items) {}

    private record LikedVideoItem(String id, LikedVideoSnippet snippet) {}

    private record LikedVideoSnippet(String title, String channelTitle, String categoryId) {}
}
