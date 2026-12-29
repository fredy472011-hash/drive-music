package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.InteraccionEntity;
import com.fredy.drivemusic.entity.TiempoEscuchaEntity;
import com.fredy.drivemusic.entity.TrackEntity;
import com.fredy.drivemusic.entity.UsuarioPerfilEntity;
import com.fredy.drivemusic.model.AgregarTrackRequest;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.DescubrirResponse;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.Track;
import com.fredy.drivemusic.model.TrackEscuchadaDto;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import com.fredy.drivemusic.repository.InteraccionRepository;
import com.fredy.drivemusic.repository.TiempoEscuchaRepository;
import com.fredy.drivemusic.repository.TrackRepository;
import com.fredy.drivemusic.repository.UsuarioPerfilRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CatalogoService {

    public static final String USUARIO_LOCAL_ID = "local";

    private static final Pattern YOUTUBE_ID_PATTERN = Pattern.compile(
            "(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/)|youtu\\.be/)([A-Za-z0-9_-]{11})"
    );
    private static final Pattern RAW_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private final TrackRepository trackRepository;
    private final UsuarioPerfilRepository perfilRepository;
    private final InteraccionRepository interaccionRepository;
    private final TiempoEscuchaRepository tiempoEscuchaRepository;
    private final YouTubeDiscoveryService discoveryService;
    private final JdbcTemplate jdbcTemplate;
    private final RestClient oembedClient;
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Integer>> impresionesPorUsuario = new ConcurrentHashMap<>();

    public CatalogoService(
            TrackRepository trackRepository,
            UsuarioPerfilRepository perfilRepository,
            InteraccionRepository interaccionRepository,
            TiempoEscuchaRepository tiempoEscuchaRepository,
            YouTubeDiscoveryService discoveryService,
            JdbcTemplate jdbcTemplate) {
        this.trackRepository = trackRepository;
        this.perfilRepository = perfilRepository;
        this.interaccionRepository = interaccionRepository;
        this.tiempoEscuchaRepository = tiempoEscuchaRepository;
        this.discoveryService = discoveryService;
        this.jdbcTemplate = jdbcTemplate;
        this.oembedClient = RestClient.builder().baseUrl("https://www.youtube.com").build();
    }

    @PostConstruct
    @Transactional
    public void inicializarSemilla() {
        asegurarEsquemaCompatible();
        if (trackRepository.count() == 0) {
            trackRepository.saveAll(List.of(
                    new TrackEntity("p1", "Rj4RfirEoQQ", "Murder In My Mind", "Kordhell", "KORDHELL", Categoria.DRIFT_PHONK, "Drift Phonk", 15, "SEMILLA"),
                    new TrackEntity("p2", "ao4RCon11eY", "Close Eyes", "DVRST", "DVRST", Categoria.SYNTH_PHONK, "Atmospheric Phonk", 14, "SEMILLA"),
                    new TrackEntity("p3", "317RHaFF7Xk", "METAMORPHOSIS", "INTERWORLD", "PHONK DOMAIN", Categoria.PHONK_HOUSE, "Phonk House", 14, "SEMILLA"),
                    new TrackEntity("p4", "_xv5rO_0PZM", "Sahara (Slowed + Reverb)", "Hensonn", "SLOWERB", Categoria.DRIFT_PHONK, "Drift / Bass", 13, "SEMILLA"),
                    new TrackEntity("p5", "NS8DPG62Fto", "Override", "KSLV Noh", "KSLV", Categoria.DRIFT_PHONK, "Drift Phonk", 13, "SEMILLA"),
                    new TrackEntity("p6", "z9nHtotESH4", "Scary Garry", "Kaito Shoma", "Kaito Shoma", Categoria.DARK_PHONK, "Dark Phonk", 12, "SEMILLA"),
                    new TrackEntity("p7", "BRh3Esg0jV4", "RAVE", "Dxrk ダーク", "Non Copyright Songs", Categoria.PHONK_HOUSE, "Phonk House", 12, "SEMILLA"),
                    new TrackEntity("p8", "r0zG_BPlBAQ", "NEON BLADE", "MoonDeity", "MoonDeity", Categoria.DARK_PHONK, "Dark Phonk", 12, "SEMILLA"),
                    new TrackEntity("p9", "4xDzrJKXOOY", "Synthwave Radio - Beats to Chill / Drive", "Lofi Girl", "Lofi Girl", Categoria.SYNTH_PHONK, "Night Drive", 10, "SEMILLA"),
                    new TrackEntity("p10", "K4DyBUG242c", "On & On (feat. Daniel Levi)", "Cartoon & Jéja", "NoCopyrightSounds", Categoria.PHONK_HOUSE, "Electrónica", 9, "SEMILLA")
            ));
        }

        if (!perfilRepository.existsById(USUARIO_LOCAL_ID)) {
            perfilRepository.save(new UsuarioPerfilEntity(USUARIO_LOCAL_ID, "Fredy (Local)", "", ""));
        }
    }

    private void asegurarEsquemaCompatible() {
        ejecutarSqlSeguro("ALTER TABLE perfiles ADD COLUMN IF NOT EXISTS afinidad_urbano integer DEFAULT 0 NOT NULL");
        ejecutarSqlSeguro("ALTER TABLE perfiles ADD COLUMN IF NOT EXISTS afinidad_pop integer DEFAULT 0 NOT NULL");
        ejecutarSqlSeguro("ALTER TABLE tracks DROP CONSTRAINT IF EXISTS tracks_categoria_check");
        ejecutarSqlSeguro("ALTER TABLE interacciones DROP CONSTRAINT IF EXISTS interacciones_tipo_check");
        ejecutarSqlSeguro("UPDATE tracks SET artista = 'XZEEZ', categoria = 'PHONK_HOUSE' WHERE LOWER(titulo) LIKE '%xzeez%' OR LOWER(artista) LIKE '%xzeez%'");
        ejecutarSqlSeguro("UPDATE tracks SET artista = REPLACE(artista, ' - Topic', '') WHERE artista LIKE '% - Topic'");
        ejecutarSqlSeguro("UPDATE tracks SET categoria = 'POP' WHERE (LOWER(artista) LIKE '%michael jackson%' OR LOWER(artista) LIKE '%lady gaga%' OR LOWER(artista) LIKE '%kehlani%' OR LOWER(artista) LIKE '%miguel%' OR LOWER(artista) LIKE '%the weeknd%' OR LOWER(artista) LIKE '%dua lipa%') AND categoria = 'DRIFT_PHONK'");
        ejecutarSqlSeguro("UPDATE tracks SET categoria = 'POP' WHERE (LOWER(artista) LIKE '%britney spears%' OR LOWER(artista) LIKE '%lady gaga%' OR LOWER(artista) LIKE '%the weeknd%' OR LOWER(artista) LIKE '%dua lipa%' OR LOWER(artista) LIKE '%michael jackson%' OR LOWER(artista) LIKE '%madonna%' OR LOWER(artista) LIKE '%george michael%' OR LOWER(artista) LIKE '%bruno mars%' OR LOWER(artista) LIKE '%silk sonic%' OR LOWER(artista) LIKE '%purple disco machine%' OR LOWER(artista) LIKE '%eurythmics%' OR LOWER(artista) LIKE '%janet jackson%' OR LOWER(artista) LIKE '%cyndi lauper%' OR LOWER(artista) LIKE '%prince%' OR LOWER(artista) LIKE '%daft punk%' OR LOWER(artista) LIKE '%whitney houston%' OR LOWER(artista) LIKE '%rihanna%' OR LOWER(artista) LIKE '%justin timberlake%' OR LOWER(artista) LIKE '%ariana grande%' OR LOWER(artista) LIKE '%harry styles%' OR LOWER(artista) LIKE '%katy perry%' OR LOWER(artista) LIKE '%avril lavigne%' OR LOWER(artista) LIKE '%kesha%' OR LOWER(artista) LIKE '%ke$ha%' OR LOWER(artista) LIKE '%p!nk%' OR LOWER(artista) LIKE '%icona pop%' OR LOWER(artista) LIKE '%maroon 5%') AND categoria IN ('MIX_URBANO', 'DRIFT_PHONK')");
        ejecutarSqlSeguro("UPDATE tracks SET categoria = 'SYNTH_PHONK' WHERE (LOWER(artista) LIKE '%kavinsky%' OR LOWER(artista) LIKE '%the midnight%') AND categoria IN ('MIX_URBANO', 'DRIFT_PHONK')");
        ejecutarSqlSeguro("UPDATE tracks SET categoria = 'MIX_URBANO' WHERE (LOWER(artista) LIKE '%bad bunny%' OR LOWER(artista) LIKE '%50 cent%' OR LOWER(artista) LIKE '%akon%' OR LOWER(artista) LIKE '%karol g%' OR LOWER(artista) LIKE '%feid%' OR LOWER(artista) LIKE '%young miko%' OR LOWER(artista) LIKE '%rauw alejandro%' OR LOWER(artista) LIKE '%j balvin%' OR LOWER(artista) LIKE '%maluma%' OR LOWER(artista) LIKE '%ozuna%' OR LOWER(artista) LIKE '%myke towers%' OR LOWER(artista) LIKE '%quevedo%' OR LOWER(artista) LIKE '%bizarrap%' OR LOWER(artista) LIKE '%duki%' OR LOWER(artista) LIKE '%peso pluma%' OR LOWER(artista) LIKE '%anuel%' OR LOWER(artista) LIKE '%daddy yankee%' OR LOWER(artista) LIKE '%don omar%' OR LOWER(artista) LIKE '%nicky jam%' OR LOWER(artista) LIKE '%arcangel%' OR LOWER(titulo) LIKE '%classy 101%' OR LOWER(titulo) LIKE '%rauw alejandro%') AND categoria IN ('POP', 'DRIFT_PHONK', 'PHONK_HOUSE')");
        // Limpieza segura de ruido (temas navideños, mixes de 1 hora y streams RSS que entraron por error y NO tienen Me gusta)
        ejecutarSqlSeguro("""
                DELETE FROM tracks
                WHERE id NOT IN (SELECT track_id FROM interacciones WHERE tipo = 'LIKE')
                  AND (
                    LOWER(titulo) LIKE '%christmas%'
                    OR LOWER(titulo) LIKE '%xmas%'
                    OR LOWER(titulo) LIKE '%villancico%'
                    OR LOWER(titulo) LIKE '%santa claus%'
                    OR LOWER(titulo) LIKE '%first noel%'
                    OR LOWER(titulo) LIKE '%frosty the snowman%'
                    OR LOWER(titulo) LIKE '%do you hear what i hear%'
                    OR LOWER(titulo) LIKE '%on stage%'
                    OR LOWER(titulo) LIKE '%(live)%'
                    OR LOWER(titulo) LIKE '%live from the%'
                    OR LOWER(titulo) LIKE '%son of man%'
                    OR LOWER(titulo) LIKE '%greatest hits mix%'
                    OR LOWER(titulo) LIKE '%audio jukebox%'
                    OR LOWER(titulo) LIKE '%jukebox%'
                    OR LOWER(titulo) LIKE '%top 20 songs%'
                    OR LOWER(titulo) LIKE '%start studying now%'
                    OR LOWER(titulo) LIKE '%fireplace%'
                    OR LOWER(titulo) LIKE '%el hombre del saco%'
                    OR LOWER(etiqueta) LIKE '%inta eyh%'
                    OR (LOWER(artista) LIKE '%feid%' AND LOWER(titulo) LIKE '%rauw alejandro%')
                  )
                """);
        ejecutarSqlSeguro("DELETE FROM interacciones a USING interacciones b WHERE a.id < b.id AND a.usuario_id = b.usuario_id AND a.track_id = b.track_id AND a.tipo = 'LIKE' AND b.tipo = 'LIKE'");
    }

    private void ejecutarSqlSeguro(String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ignored) {
            // Ignorar diferencias dialectales entre H2 y PostgreSQL
        }
    }

    @Transactional(readOnly = true)
    public List<Track> listar(String usuarioId, Categoria filtro) {
        List<TrackEntity> todos = trackRepository.findAll();
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(usuarioId);
        InteraccionesUsuarioResumen resumen = resumirInteracciones(todos, interacciones);

        return todos.stream()
                .filter(t -> !estaBloqueado(t, resumen.bloqueadosIds(), resumen.clavesCancionesBloqueadas()))
                .filter(t -> filtro == null || t.getCategoria() == filtro)
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public TrackEscuchadaDto registrarEscucha(String usuarioId, String trackId, int segundos, boolean completa) {
        if (segundos <= 0) {
            throw new IllegalArgumentException("Los segundos deben ser mayores a 0");
        }
        int seguros = Math.min(segundos, 120);
        TrackEntity track = trackRepository.findById(trackId)
                .orElseThrow(() -> new NoSuchElementException("No existe el track " + trackId));
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");

        TiempoEscuchaEntity registro = tiempoEscuchaRepository
                .findByUsuarioIdAndTrackId(perfil.getId(), track.getId())
                .orElseGet(() -> new TiempoEscuchaEntity(perfil.getId(), track.getId()));
        registro.sumarEscucha(seguros, completa);
        registro = tiempoEscuchaRepository.save(registro);

        return toTrackEscuchadaDto(track, registro);
    }

    @Transactional(readOnly = true)
    public List<TrackEscuchadaDto> obtenerTopEscuchadas(String usuarioId) {
        List<TrackEntity> todos = trackRepository.findAll();
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(usuarioId);
        InteraccionesUsuarioResumen resumen = resumirInteracciones(todos, interacciones);
        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(todos);
        List<TiempoEscuchaEntity> tiempos = tiempoEscuchaRepository.findByUsuarioIdOrderBySegundosEscuchadosDesc(usuarioId);
        return construirTopEscuchadas(
                tiempos,
                tracksPorId,
                resumen.bloqueadosIds(),
                resumen.clavesCancionesBloqueadas(),
                10
        );
    }

    @Transactional
    public EstadoRecomendacion obtenerEstado(String usuarioId, Categoria filtro, String actualId) {
        return obtenerEstado(usuarioId, filtro, actualId, null);
    }

    @Transactional
    public EstadoRecomendacion obtenerEstado(String usuarioId, Categoria filtro, String actualId, String sintonia) {
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        return construirEstado(perfil, filtro, actualId, null, sintonia);
    }

    @Transactional
    public EstadoRecomendacion registrarVoto(
            String usuarioId,
            String trackId,
            TipoVoto tipo,
            Categoria filtro,
            String actualId) {
        return registrarVoto(usuarioId, trackId, tipo, filtro, actualId, null);
    }

    @Transactional
    public EstadoRecomendacion registrarVoto(
            String usuarioId,
            String trackId,
            TipoVoto tipo,
            Categoria filtro,
            String actualId,
            String sintonia) {
        TrackEntity track = trackRepository.findById(trackId)
                .orElseThrow(() -> new NoSuchElementException("No existe el track " + trackId));

        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        String sonandoId = (actualId != null && !actualId.isBlank()) ? actualId : trackId;

        switch (tipo) {
            case LIKE -> {
                if (!interaccionRepository.existsByUsuarioIdAndTrackIdAndTipo(perfil.getId(), track.getId(), TipoVoto.LIKE)) {
                    interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), TipoVoto.LIKE));
                    perfil.ajustarAfinidad(track.getCategoria(), 2);
                    perfilRepository.save(perfil);
                }
                return construirEstado(perfil, filtro, sonandoId, null, sintonia);
            }
            case UNLIKE -> {
                long borrados = interaccionRepository.deleteByUsuarioIdAndTrackIdAndTipo(perfil.getId(), track.getId(), TipoVoto.LIKE);
                if (borrados > 0) {
                    int afinActual = perfil.obtenerAfinidad(track.getCategoria());
                    if (afinActual > 0) {
                        perfil.ajustarAfinidad(track.getCategoria(), -Math.min(2, afinActual));
                        perfilRepository.save(perfil);
                    }
                }
                return construirEstado(perfil, filtro, sonandoId, null, sintonia);
            }
            case DISLIKE -> {
                interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), TipoVoto.DISLIKE));
                perfil.ajustarAfinidad(track.getCategoria(), -2);
                perfilRepository.save(perfil);
                if (!sonandoId.equals(trackId)) {
                    return construirEstado(perfil, filtro, sonandoId, null, sintonia);
                }
                return construirEstado(perfil, filtro, null, trackId, sintonia);
            }
            case SKIP -> {
                interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), TipoVoto.SKIP));
                return construirEstado(perfil, filtro, null, trackId, sintonia);
            }
        }
        return construirEstado(perfil, filtro, sonandoId, null, sintonia);
    }

    @Transactional
    public Track agregarDesdeUrl(String usuarioId, AgregarTrackRequest request) {
        String youtubeId = extraerYoutubeId(request.urlYoutube().trim());

        TrackEntity guardada = trackRepository.findByYoutubeId(youtubeId).orElse(null);
        if (guardada == null) {
            String titulo = "Track de YouTube (" + youtubeId + ")";
            String canal = "YouTube";

            try {
                OEmbedResponse meta = oembedClient.get()
                        .uri("/oembed?url=https://www.youtube.com/watch?v={id}&format=json", youtubeId)
                        .retrieve()
                        .body(OEmbedResponse.class);
                if (meta != null) {
                    if (meta.title() != null && !meta.title().isBlank()) {
                        titulo = meta.title();
                    }
                    if (meta.author_name() != null && !meta.author_name().isBlank()) {
                        canal = YouTubeDiscoveryService.limpiarNombreCanalOArtista(meta.author_name());
                    }
                }
            } catch (Exception ignored) {
                // Conservamos el título por defecto si oEmbed falla
            }

            String artista = YouTubeDiscoveryService.extraerArtistaDeTitulo(titulo, canal);
            Categoria catFinal = discoveryService.detectarCategoria(artista, titulo, request.categoria());
            String etiqueta = (request.etiqueta() == null || request.etiqueta().isBlank())
                    ? "Tu música"
                    : request.etiqueta().trim();

            guardada = trackRepository.save(new TrackEntity(
                    "u-" + UUID.randomUUID().toString().substring(0, 8),
                    youtubeId,
                    titulo,
                    artista,
                    canal,
                    catFinal,
                    etiqueta,
                    16,
                    "USUARIO"
            ));
        }

        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        if (!interaccionRepository.existsByUsuarioIdAndTrackIdAndTipo(perfil.getId(), guardada.getId(), TipoVoto.LIKE)) {
            interaccionRepository.save(new InteraccionEntity(perfil.getId(), guardada.getId(), TipoVoto.LIKE));
            perfil.ajustarAfinidad(guardada.getCategoria(), 2);
            perfilRepository.save(perfil);
        }

        List<TrackEntity> similares = discoveryService.descubrirSimilaresParaArtista(
                guardada.getArtista(),
                guardada.getCategoria()
        );
        Set<String> vistosEnLote = new HashSet<>();
        for (TrackEntity sim : similares) {
            if (vistosEnLote.add(sim.getYoutubeId()) && !trackRepository.existsByYoutubeId(sim.getYoutubeId())) {
                trackRepository.save(sim);
            }
        }

        return toDto(guardada);
    }

    @Transactional
    public DescubrirResponse sincronizarLikesDeCuentaYouTube(
            String usuarioId,
            String oauthAccessToken,
            String actualId) {
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Usuario Google", "", "");
        List<TrackEntity> importados = discoveryService.importarLikesDeCuentaYouTube(oauthAccessToken);
        int nuevos = 0;

        for (TrackEntity candidato : importados) {
            TrackEntity track = trackRepository.findByYoutubeId(candidato.getYoutubeId()).orElse(null);
            if (track == null) {
                track = trackRepository.save(candidato);
                nuevos++;
            }
            if (!interaccionRepository.existsByUsuarioIdAndTrackIdAndTipo(perfil.getId(), track.getId(), TipoVoto.LIKE)) {
                interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), TipoVoto.LIKE));
                perfil.ajustarAfinidad(track.getCategoria(), 2);
            }
        }
        perfilRepository.save(perfil);

        EstadoRecomendacion estado = construirEstado(perfil, null, actualId, null);
        return new DescubrirResponse(nuevos, "Cuenta de YouTube", estado, List.of());
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(String usuarioId, Categoria filtro, String consulta) {
        return descubrirNuevos(usuarioId, filtro, consulta, null, null, null);
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(String usuarioId, Categoria filtro, String consulta, String actualId) {
        return descubrirNuevos(usuarioId, filtro, consulta, actualId, null, null);
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(
            String usuarioId,
            Categoria filtro,
            String consulta,
            String actualId,
            String rotarIdsCsv) {
        return descubrirNuevos(usuarioId, filtro, consulta, actualId, rotarIdsCsv, null);
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(
            String usuarioId,
            Categoria filtro,
            String consulta,
            String actualId,
            String rotarIdsCsv,
            String sintonia) {
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        List<TrackEntity> todos = new ArrayList<>(trackRepository.findAll());
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());
        List<TiempoEscuchaEntity> tiempos = tiempoEscuchaRepository.findByUsuarioIdOrderBySegundosEscuchadosDesc(perfil.getId());

        InteraccionesUsuarioResumen resumen = resumirInteracciones(todos, interacciones);
        Set<String> bloqueados = resumen.bloqueadosIds();
        Set<String> clavesCancionesBloqueadas = resumen.clavesCancionesBloqueadas();

        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(todos);
        Map<String, Long> segundosPorArtista = calcularSegundosPorArtista(tiempos, tracksPorId, bloqueados, clavesCancionesBloqueadas);
        Set<String> artistasRechazadosNetos = calcularArtistasRechazadosNetos(
                resumen.dislikesPorArtista(),
                resumen.likesPorArtista(),
                segundosPorArtista
        );

        TrackEntity actualTrack = resolverTrackPorId(todos, actualId, bloqueados, clavesCancionesBloqueadas);
        boolean esBusqueda = consulta != null && !consulta.isBlank();
        Categoria filtroEfectivo = (!esBusqueda && filtro == null && actualTrack != null)
                ? actualTrack.getCategoria()
                : filtro;

        List<String> artistasFavoritos = extraerArtistasFavoritos(
                todos, interacciones, tiempos, clavesCancionesBloqueadas, artistasRechazadosNetos
        );
        List<String> ultimasCancionesFav = extraerTitulosFavoritosRecientes(
                todos, interacciones, bloqueados, clavesCancionesBloqueadas, artistasRechazadosNetos, filtroEfectivo, 10
        );
        List<String> topCancionesEscuchadas = extraerTopCancionesEscuchadasTexto(
                todos, tiempos, bloqueados, clavesCancionesBloqueadas, filtroEfectivo, 5
        );
        List<String> evitarParaIa = extraerEvitarParaIa(todos, interacciones, 10);

        List<YouTubeDiscoveryService.ArtistaSemilla> semillas = extraerSemillasContextuales(
                todos,
                interacciones,
                tiempos,
                bloqueados,
                clavesCancionesBloqueadas,
                artistasRechazadosNetos,
                actualTrack,
                filtroEfectivo
        );

        int agregados = 0;
        String primerNuevoId = null;
        String fuente;
        List<Track> resultadosBusqueda = new ArrayList<>();
        Set<String> recienAgregadosIds = new HashSet<>();
        Set<String> rotarIds = parsearIdsCsv(rotarIdsCsv);

        if (esBusqueda) {
            String terminoLimpio = consulta.trim();
            List<TrackEntity> candidatosCombinados = new ArrayList<>();
            Set<String> youtubeIdsIncluidos = new HashSet<>();

            // 1. Coincidencias reales ya existentes en la base de datos local (tipo ILIKE normalizado sin tildes)
            for (TrackEntity t : todos) {
                if (estaBloqueado(t, bloqueados, clavesCancionesBloqueadas)) continue;
                if (filtro != null && t.getCategoria() != filtro) continue;
                if (YouTubeDiscoveryService.coincideConBusqueda(t.getTitulo(), t.getArtista(), t.getCanal(), terminoLimpio)) {
                    if (youtubeIdsIncluidos.add(t.getYoutubeId())) {
                        candidatosCombinados.add(t);
                    }
                }
            }

            // 2. Búsqueda en vivo en YouTube (API v3 + fallback InnerTube sin cuota + Gemini IA para frases; 0% RSS)
            var resultado = discoveryService.descubrirContextual(
                    filtro,
                    semillas,
                    terminoLimpio,
                    actualTrack != null ? actualTrack.getArtista() : null,
                    actualTrack != null ? actualTrack.getTitulo() : null,
                    artistasFavoritos
            );
            fuente = resultado.candidatos().isEmpty() && !candidatosCombinados.isEmpty()
                    ? "Catálogo local"
                    : resultado.fuente();

            for (TrackEntity candidato : resultado.candidatos()) {
                if (estaBloqueado(candidato, bloqueados, clavesCancionesBloqueadas)) continue;
                TrackEntity existente = trackRepository.findByYoutubeId(candidato.getYoutubeId()).orElse(null);
                if (existente != null) {
                    if (!estaBloqueado(existente, bloqueados, clavesCancionesBloqueadas)
                            && youtubeIdsIncluidos.add(existente.getYoutubeId())) {
                        candidatosCombinados.add(existente);
                    }
                } else if (youtubeIdsIncluidos.add(candidato.getYoutubeId())) {
                    TrackEntity guardado = trackRepository.save(candidato);
                    todos.add(guardado);
                    agregados++;
                    recienAgregadosIds.add(guardado.getId());
                    candidatosCombinados.add(guardado);
                }
            }

            candidatosCombinados.sort(Comparator.comparingInt(
                    (TrackEntity t) -> puntajeRelevanciaBusqueda(t, terminoLimpio)).reversed());

            for (TrackEntity t : candidatosCombinados) {
                resultadosBusqueda.add(toDto(t));
                if (primerNuevoId == null) primerNuevoId = t.getId();
                if (resultadosBusqueda.size() >= 16) break;
            }
        } else {
            TrackEntity anclaPersonal = buscarAnclaPersonal(
                    tracksPorId,
                    tiempos,
                    interacciones,
                    bloqueados,
                    clavesCancionesBloqueadas,
                    artistasRechazadosNetos,
                    filtroEfectivo,
                    actualTrack
            );
            var resultado = discoveryService.descubrirContextual(
                    filtroEfectivo,
                    semillas,
                    null,
                    actualTrack != null ? actualTrack.getArtista() : null,
                    actualTrack != null ? actualTrack.getTitulo() : null,
                    actualTrack != null ? actualTrack.getYoutubeId() : null,
                    anclaPersonal != null ? anclaPersonal.getYoutubeId() : null,
                    anclaPersonal != null ? anclaPersonal.getArtista() : null,
                    artistasFavoritos,
                    ultimasCancionesFav,
                    topCancionesEscuchadas,
                    evitarParaIa
            );
            fuente = resultado.fuente();
            Set<String> vistosEnLote = new HashSet<>();
            for (TrackEntity candidato : resultado.candidatos()) {
                if (estaBloqueado(candidato, bloqueados, clavesCancionesBloqueadas)) {
                    continue;
                }
                if (vistosEnLote.add(candidato.getYoutubeId())
                        && !trackRepository.existsByYoutubeId(candidato.getYoutubeId())) {
                    TrackEntity guardado = trackRepository.save(candidato);
                    recienAgregadosIds.add(guardado.getId());
                    if (primerNuevoId == null) {
                        primerNuevoId = guardado.getId();
                    }
                    agregados++;
                }
            }
        }

        String idConservar = (actualId != null && !actualId.isBlank()) ? actualId : primerNuevoId;
        EstadoRecomendacion estado = construirEstado(
                perfil,
                filtro,
                idConservar,
                null,
                esBusqueda ? Set.of() : recienAgregadosIds,
                esBusqueda ? Set.of() : rotarIds,
                sintonia
        );
        return new DescubrirResponse(agregados, fuente, estado, resultadosBusqueda);
    }

    private TrackEntity buscarAnclaPersonal(
            Map<String, TrackEntity> tracksPorId,
            List<TiempoEscuchaEntity> tiempos,
            List<InteraccionEntity> interacciones,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas,
            Set<String> artistasRechazadosNetos,
            Categoria filtroEfectivo,
            TrackEntity actualTrack) {
        String claveArtistaActual = actualTrack != null ? claveArtistaPrincipal(actualTrack.getArtista()) : null;

        for (TiempoEscuchaEntity te : tiempos) {
            if (te.getSegundosEscuchados() < 45L) continue;
            TrackEntity t = tracksPorId.get(te.getTrackId());
            if (t == null || estaBloqueado(t, bloqueados, clavesCancionesBloqueadas)) continue;
            if (filtroEfectivo != null && t.getCategoria() != filtroEfectivo) continue;
            String clave = claveArtistaPrincipal(t.getArtista());
            if (artistasRechazadosNetos.contains(clave)) continue;
            if (claveArtistaActual != null && claveArtistaActual.equals(clave)) continue;
            return t;
        }

        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            TrackEntity t = tracksPorId.get(inter.getTrackId());
            if (t == null || estaBloqueado(t, bloqueados, clavesCancionesBloqueadas)) continue;
            if (filtroEfectivo != null && t.getCategoria() != filtroEfectivo) continue;
            String clave = claveArtistaPrincipal(t.getArtista());
            if (artistasRechazadosNetos.contains(clave)) continue;
            if (claveArtistaActual != null && claveArtistaActual.equals(clave)) continue;
            return t;
        }

        return null;
    }

    private int puntajeRelevanciaBusqueda(TrackEntity track, String consulta) {
        String normQ = YouTubeDiscoveryService.normalizarBusqueda(consulta);
        String normArtista = YouTubeDiscoveryService.normalizarBusqueda(track.getArtista());
        String normTitulo = YouTubeDiscoveryService.normalizarBusqueda(track.getTitulo());
        String normCanal = YouTubeDiscoveryService.normalizarBusqueda(track.getCanal());

        int score = 0;
        if (normArtista.equals(normQ)) {
            score += 520;
        } else if (normArtista.contains(normQ) || (normQ.contains(normArtista) && normArtista.length() >= 4)) {
            score += 340;
        }
        if (normTitulo.startsWith(normQ + " ")) {
            score += 240;
        } else if (normTitulo.contains(normQ)) {
            score += 170;
        }
        if (normTitulo.contains("official") || normTitulo.contains("oficial") || normCanal.contains("vevo")) {
            score += 65;
        }
        if (normTitulo.contains("greatest hits") || normTitulo.contains("megamix") || normTitulo.contains("hour")) {
            score -= 400;
        }
        return score + track.getPuntajeBase();
    }

    private TrackEntity resolverTrackPorId(
            List<TrackEntity> todos,
            String id,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas) {
        if (id == null || id.isBlank()) return null;
        for (TrackEntity t : todos) {
            if (t.getId().equals(id)) {
                return estaBloqueado(t, bloqueados, clavesCancionesBloqueadas) ? null : t;
            }
        }
        return null;
    }

    private Set<String> parsearIdsCsv(String csv) {
        if (csv == null || csv.isBlank()) return Set.of();
        Set<String> ids = new HashSet<>();
        for (String parte : csv.split(",")) {
            String limpio = parte.trim();
            if (!limpio.isEmpty()) {
                ids.add(limpio);
            }
        }
        return ids;
    }

    @Transactional
    public UsuarioPerfilEntity sincronizarPerfilOAuth(String usuarioId, String nombre, String email, String avatarUrl) {
        UsuarioPerfilEntity perfil = perfilRepository.findById(usuarioId).orElse(null);
        if (perfil == null) {
            perfil = new UsuarioPerfilEntity(usuarioId, nombre, email, avatarUrl);
        } else {
            if (nombre != null && !nombre.isBlank()) perfil.setNombre(nombre);
            if (email != null && !email.isBlank()) perfil.setEmail(email);
            if (avatarUrl != null && !avatarUrl.isBlank()) perfil.setAvatarUrl(avatarUrl);
        }
        return perfilRepository.save(perfil);
    }

    private UsuarioPerfilEntity obtenerOCrearPerfil(String usuarioId, String nombre, String email, String avatarUrl) {
        return perfilRepository.findById(usuarioId)
                .orElseGet(() -> perfilRepository.save(new UsuarioPerfilEntity(usuarioId, nombre, email, avatarUrl)));
    }

    private EstadoRecomendacion construirEstado(
            UsuarioPerfilEntity perfil,
            Categoria filtro,
            String actualId,
            String excluirId) {
        return construirEstado(perfil, filtro, actualId, excluirId, Set.of(), Set.of(), null);
    }

    private EstadoRecomendacion construirEstado(
            UsuarioPerfilEntity perfil,
            Categoria filtro,
            String actualId,
            String excluirId,
            String sintonia) {
        return construirEstado(perfil, filtro, actualId, excluirId, Set.of(), Set.of(), sintonia);
    }

    private EstadoRecomendacion construirEstado(
            UsuarioPerfilEntity perfil,
            Categoria filtro,
            String actualId,
            String excluirId,
            Set<String> recienAgregadosIds,
            Set<String> rotarIds,
            String sintonia) {

        String modoSintonia = normalizarSintonia(sintonia);
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());
        List<TrackEntity> todos = trackRepository.findAll();
        InteraccionesUsuarioResumen resumen = resumirInteracciones(todos, interacciones);
        Set<String> bloqueados = resumen.bloqueadosIds();
        Set<String> clavesCancionesBloqueadas = resumen.clavesCancionesBloqueadas();
        Set<String> vistos = resumen.vistosIds();
        Set<String> favoritosIds = resumen.favoritosIds();

        sincronizarAfinidadExacta(perfil, todos, favoritosIds, bloqueados);

        List<TiempoEscuchaEntity> tiempos = tiempoEscuchaRepository.findByUsuarioIdOrderBySegundosEscuchadosDesc(perfil.getId());
        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(todos);
        Map<String, Long> segundosPorArtista = new HashMap<>();
        Map<Categoria, Long> segundosPorCat = new EnumMap<>(Categoria.class);
        Map<String, Instant> ultimaEscuchaPorTrack = new HashMap<>();
        Map<String, Long> segundosPorTrack = new HashMap<>();
        Map<String, Integer> reproduccionesPorTrack = new HashMap<>();
        Map<String, Integer> completadasPorArtista = new HashMap<>();
        long segundosTotales = 0L;

        for (TiempoEscuchaEntity te : tiempos) {
            TrackEntity track = tracksPorId.get(te.getTrackId());
            if (track == null || estaBloqueado(track, bloqueados, clavesCancionesBloqueadas)) continue;
            long seg = te.getSegundosEscuchados();
            if (seg > 0) {
                segundosTotales += seg;
                segundosPorTrack.put(track.getId(), seg);
                segundosPorArtista.merge(claveArtistaPrincipal(track.getArtista()), seg, Long::sum);
                segundosPorCat.merge(track.getCategoria(), seg, Long::sum);
            }
            if (te.getReproducciones() > 0) {
                reproduccionesPorTrack.put(track.getId(), te.getReproducciones());
                completadasPorArtista.merge(claveArtistaPrincipal(track.getArtista()), te.getReproducciones(), Integer::sum);
            }
            if (te.getUltimaEscucha() != null) {
                ultimaEscuchaPorTrack.put(track.getId(), te.getUltimaEscucha());
            }
        }

        List<TrackEscuchadaDto> topEscuchadas = construirTopEscuchadas(
                tiempos, tracksPorId, bloqueados, clavesCancionesBloqueadas, 12
        );
        long minutosEscuchadosTotales = segundosTotales / 60L;

        Map<String, Integer> afinidadArtista = calcularAfinidadPorArtista(todos, interacciones);
        Map<Categoria, Integer> bonoRecienteCat = calcularBonoRecientePorCategoria(todos, interacciones);
        Set<String> artistasRechazadosNetos = calcularArtistasRechazadosNetos(
                resumen.dislikesPorArtista(),
                resumen.likesPorArtista(),
                segundosPorArtista
        );
        List<String> artistasFavoritos = extraerArtistasFavoritos(
                todos, interacciones, tiempos, clavesCancionesBloqueadas, artistasRechazadosNetos
        );
        Map<Categoria, Integer> mapaAfinidad = mapaAfinidad(perfil);
        Instant ahora = Instant.now();

        Set<String> artistasSesionReciente = extraerArtistasSesionReciente(
                tracksPorId, tiempos, interacciones, bloqueados, clavesCancionesBloqueadas, artistasRechazadosNetos, ahora
        );
        Map<String, Integer> quickSkipsPorArtista = new HashMap<>();
        for (String skippedTrackId : resumen.ultimoSkipPorTrack().keySet()) {
            if (segundosPorTrack.getOrDefault(skippedTrackId, 0L) < 20L) {
                TrackEntity skippedTrack = tracksPorId.get(skippedTrackId);
                if (skippedTrack != null) {
                    quickSkipsPorArtista.merge(claveArtistaPrincipal(skippedTrack.getArtista()), 1, Integer::sum);
                }
            }
        }
        ConcurrentHashMap<String, Integer> impresionesUsuario = impresionesPorUsuario.computeIfAbsent(
                perfil.getId(),
                k -> new ConcurrentHashMap<>()
        );
        boolean sinFiltroExplicito = filtro == null;

        List<TrackEntity> disponibles = new ArrayList<>(todos.stream()
                .filter(t -> !estaBloqueado(t, bloqueados, clavesCancionesBloqueadas))
                .filter(t -> !favoritosIds.contains(t.getId()))
                .filter(t -> filtro == null || t.getCategoria() == filtro)
                .toList());

        // 1. Resolver PRIMERO la canción actual para que toda la cola sea 100% coherente con lo que suena
        TrackEntity actual = resolverTrackPorId(todos, actualId, bloqueados, clavesCancionesBloqueadas);
        if (actual == null && !disponibles.isEmpty()) {
            List<TrackEntity> preOrden = disponibles.stream()
                    .filter(t -> excluirId == null || !t.getId().equals(excluirId))
                    .sorted(Comparator.comparingInt((TrackEntity t) ->
                            calcularPuntaje(
                                    t,
                                    perfil,
                                    null,
                                    null,
                                    sinFiltroExplicito,
                                    null,
                                    afinidadArtista,
                                    bonoRecienteCat,
                                    segundosPorArtista,
                                    segundosPorCat,
                                    completadasPorArtista,
                                    artistasSesionReciente,
                                    ultimaEscuchaPorTrack,
                                    segundosPorTrack,
                                    reproduccionesPorTrack,
                                    resumen.dislikesPorArtista(),
                                    resumen.likesPorArtista(),
                                    resumen.skipsPorArtista(),
                                    quickSkipsPorArtista,
                                    resumen.ultimoDislikePorArtista(),
                                    resumen.ultimoSkipPorTrack(),
                                    artistasRechazadosNetos,
                                    vistos,
                                    impresionesUsuario,
                                    recienAgregadosIds,
                                    rotarIds,
                                    modoSintonia,
                                    ahora,
                                    false
                            )).reversed()
                            .thenComparing(TrackEntity::getCreadoEn, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
            actual = preOrden.isEmpty() ? disponibles.get(0) : preOrden.get(0);
        }

        if (disponibles.isEmpty()) {
            return new EstadoRecomendacion(
                    actual != null ? toDto(actual) : null,
                    List.of(),
                    extraerFavoritos(todos, favoritosIds, bloqueados, clavesCancionesBloqueadas),
                    mapaAfinidad,
                    artistasFavoritos,
                    todos.size(),
                    true,
                    discoveryService.iaActiva(),
                    minutosEscuchadosTotales,
                    topEscuchadas
            );
        }

        Categoria estiloActivo = filtro != null
                ? filtro
                : (actual != null ? actual.getCategoria() : null);
        String claveArtistaActual = actual != null ? claveArtistaPrincipal(actual.getArtista()) : null;
        boolean tieneContextoVivo = (actualId != null && !actualId.isBlank()) || !rotarIds.isEmpty();

        Set<String> clavesExcluirDeCola = new HashSet<>();
        if (actual != null) {
            clavesExcluirDeCola.add(YouTubeDiscoveryService.claveCancionNormalizada(actual.getArtista(), actual.getTitulo()));
        }
        for (String favId : favoritosIds) {
            TrackEntity fav = tracksPorId.get(favId);
            if (fav != null) {
                clavesExcluirDeCola.add(YouTubeDiscoveryService.claveCancionNormalizada(fav.getArtista(), fav.getTitulo()));
            }
        }

        // Excluimos la canción actual, equivalentes normalizados de actual/favoritos y deduplicamos subidas repetidas
        String idActualElegido = actual != null ? actual.getId() : null;
        Map<String, TrackEntity> mejoresPorClave = new LinkedHashMap<>();
        for (TrackEntity t : disponibles) {
            if (t.getId().equals(idActualElegido)) continue;
            String claveCancion = YouTubeDiscoveryService.claveCancionNormalizada(t.getArtista(), t.getTitulo());
            if (clavesExcluirDeCola.contains(claveCancion)) continue;
            mejoresPorClave.merge(claveCancion, t, this::elegirMejorVersionTrack);
        }
        List<TrackEntity> poolRecomendaciones = new ArrayList<>(mejoresPorClave.values());

        if (!rotarIds.isEmpty()) {
            Collections.shuffle(poolRecomendaciones);
        }

        Map<String, Integer> puntajes = new HashMap<>(poolRecomendaciones.size());
        for (TrackEntity t : poolRecomendaciones) {
            puntajes.put(t.getId(), calcularPuntaje(
                    t,
                    perfil,
                    idActualElegido,
                    estiloActivo,
                    sinFiltroExplicito,
                    claveArtistaActual,
                    afinidadArtista,
                    bonoRecienteCat,
                    segundosPorArtista,
                    segundosPorCat,
                    completadasPorArtista,
                    artistasSesionReciente,
                    ultimaEscuchaPorTrack,
                    segundosPorTrack,
                    reproduccionesPorTrack,
                    resumen.dislikesPorArtista(),
                    resumen.likesPorArtista(),
                    resumen.skipsPorArtista(),
                    quickSkipsPorArtista,
                    resumen.ultimoDislikePorArtista(),
                    resumen.ultimoSkipPorTrack(),
                    artistasRechazadosNetos,
                    vistos,
                    impresionesUsuario,
                    recienAgregadosIds,
                    rotarIds,
                    modoSintonia,
                    ahora,
                    tieneContextoVivo
            ));
        }

        List<TrackEntity> ordenados = poolRecomendaciones.stream()
                .sorted(Comparator.comparingInt((TrackEntity t) -> puntajes.getOrDefault(t.getId(), 0)).reversed()
                        .thenComparing((TrackEntity t) -> tieneContextoVivo ? Instant.EPOCH : t.getCreadoEn(),
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        List<TrackEntity> candidatos = new ArrayList<>(diversificarColaContextual(
                ordenados,
                puntajes,
                estiloActivo,
                claveArtistaActual,
                afinidadArtista,
                resumen.likesPorArtista(),
                segundosPorArtista,
                tieneContextoVivo,
                modoSintonia
        ));

        // Si la canción actual no tiene LIKE ni DISLIKE, la dejamos al final de la cola completa (fuera del Top 12)
        if (actual != null
                && !favoritosIds.contains(actual.getId())
                && !estaBloqueado(actual, bloqueados, clavesCancionesBloqueadas)
                && (filtro == null || actual.getCategoria() == filtro)) {
            candidatos.add(actual);
        }

        List<Track> listaEstable = candidatos.stream()
                .map(this::toDto)
                .toList();

        registrarImpresionesTop12(impresionesUsuario, listaEstable, actual);

        return new EstadoRecomendacion(
                actual != null ? toDto(actual) : null,
                listaEstable,
                extraerFavoritos(todos, favoritosIds, bloqueados, clavesCancionesBloqueadas),
                mapaAfinidad,
                artistasFavoritos,
                todos.size(),
                true,
                discoveryService.iaActiva(),
                minutosEscuchadosTotales,
                topEscuchadas
        );
    }

    private void registrarImpresionesTop12(
            ConcurrentHashMap<String, Integer> impresionesUsuario,
            List<Track> listaEstable,
            TrackEntity actual) {
        int topLimit = Math.min(12, listaEstable.size());
        for (int i = 0; i < topLimit; i++) {
            impresionesUsuario.merge(listaEstable.get(i).id(), 1, Integer::sum);
        }
        if (actual != null) {
            impresionesUsuario.put(actual.getId(), 0);
        }
        if (impresionesUsuario.size() > 250) {
            impresionesUsuario.clear();
        } else if (topLimit > 0) {
            boolean todosSaturados = true;
            for (int i = 0; i < topLimit; i++) {
                if (impresionesUsuario.getOrDefault(listaEstable.get(i).id(), 0) <= 10) {
                    todosSaturados = false;
                    break;
                }
            }
            if (todosSaturados) {
                impresionesUsuario.replaceAll((k, v) -> Math.max(0, v - 6));
            }
        }
    }

    private Set<String> extraerArtistasSesionReciente(
            Map<String, TrackEntity> tracksPorId,
            List<TiempoEscuchaEntity> tiempos,
            List<InteraccionEntity> interacciones,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas,
            Set<String> artistasRechazadosNetos,
            Instant ahora) {
        Set<String> artistas = new HashSet<>();
        for (TiempoEscuchaEntity te : tiempos) {
            if (te.getSegundosEscuchados() < 25L || te.getUltimaEscucha() == null) continue;
            if (Duration.between(te.getUltimaEscucha(), ahora).toMinutes() >= 45L) continue;
            TrackEntity t = tracksPorId.get(te.getTrackId());
            if (t == null || estaBloqueado(t, bloqueados, clavesCancionesBloqueadas)) continue;
            String clave = claveArtistaPrincipal(t.getArtista());
            if (!artistasRechazadosNetos.contains(clave)) {
                artistas.add(clave);
            }
        }
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE || inter.getCreadoEn() == null) continue;
            if (Duration.between(inter.getCreadoEn(), ahora).toMinutes() >= 45L) continue;
            TrackEntity t = tracksPorId.get(inter.getTrackId());
            if (t == null || estaBloqueado(t, bloqueados, clavesCancionesBloqueadas)) continue;
            String clave = claveArtistaPrincipal(t.getArtista());
            if (!artistasRechazadosNetos.contains(clave)) {
                artistas.add(clave);
            }
        }
        return artistas;
    }

    static String normalizarSintonia(String sintonia) {
        if (sintonia == null || sintonia.isBlank()) {
            return "EQUILIBRADO";
        }
        String norm = sintonia.trim().toUpperCase(Locale.ROOT);
        if ("CONOCIDAS".equals(norm) || "DESCUBRIR".equals(norm)) {
            return norm;
        }
        return "EQUILIBRADO";
    }

    /**
     * Diversifica por artista manteniendo 100% el estilo que está sonando mientras haya canciones disponibles de ese estilo.
     * Elimina el antiguo zig-zag obligatorio de categorías y permite hasta 2 temas del artista en reproducción / favorito.
     */
    private List<TrackEntity> diversificarColaContextual(
            List<TrackEntity> ordenados,
            Map<String, Integer> puntajes,
            Categoria estiloActivo,
            String claveArtistaActual,
            Map<String, Integer> afinidadArtista,
            Map<String, Integer> likesPorArtista,
            Map<String, Long> segundosPorArtista,
            boolean permitirDosDeArtistaPreferido,
            String modoSintonia) {
        if (ordenados.size() <= 2) return ordenados;

        List<TrackEntity> mismoEstilo = new ArrayList<>();
        List<TrackEntity> otrosEstilos = new ArrayList<>();
        List<TrackEntity> penalizados = new ArrayList<>();
        for (TrackEntity t : ordenados) {
            if (puntajes.getOrDefault(t.getId(), 0) < 0) {
                penalizados.add(t);
            } else if (estiloActivo == null || t.getCategoria() == estiloActivo) {
                mismoEstilo.add(t);
            } else {
                otrosEstilos.add(t);
            }
        }

        List<TrackEntity> resultado = new ArrayList<>(ordenados.size());
        Map<String, Integer> conteoArtistaTop12 = new HashMap<>();
        List<TrackEntity> diferidosMismoEstilo = new ArrayList<>();
        List<TrackEntity> diferidosOtrosEstilos = new ArrayList<>();
        String ultimoArtista = null;

        // Fase 1: Llenar el Top 12 priorizando 100% el estilo que está sonando sin violar el cupo máximo por artista
        ultimoArtista = seleccionarRespetandoCupoTop12(
                mismoEstilo,
                resultado,
                diferidosMismoEstilo,
                conteoArtistaTop12,
                ultimoArtista,
                claveArtistaActual,
                afinidadArtista,
                likesPorArtista,
                segundosPorArtista,
                permitirDosDeArtistaPreferido,
                modoSintonia
        );
        ultimoArtista = seleccionarRespetandoCupoTop12(
                otrosEstilos,
                resultado,
                diferidosOtrosEstilos,
                conteoArtistaTop12,
                ultimoArtista,
                claveArtistaActual,
                afinidadArtista,
                likesPorArtista,
                segundosPorArtista,
                permitirDosDeArtistaPreferido,
                modoSintonia
        );

        // Fase 2: Agregar el resto del catálogo fuera del Top 12 y al fondo los penalizados (rechazados/vistos)
        resultado.addAll(diferidosMismoEstilo);
        resultado.addAll(diferidosOtrosEstilos);
        resultado.addAll(penalizados);

        return resultado;
    }

    private String seleccionarRespetandoCupoTop12(
            List<TrackEntity> grupo,
            List<TrackEntity> resultado,
            List<TrackEntity> diferidos,
            Map<String, Integer> conteoArtistaTop12,
            String ultimoArtistaInicial,
            String claveArtistaActual,
            Map<String, Integer> afinidadArtista,
            Map<String, Integer> likesPorArtista,
            Map<String, Long> segundosPorArtista,
            boolean permitirDosDeArtistaPreferido,
            String modoSintonia) {
        List<TrackEntity> pendientes = new ArrayList<>(grupo);
        String ultimoArtista = ultimoArtistaInicial;

        while (!pendientes.isEmpty()) {
            if (resultado.size() >= 12) {
                diferidos.addAll(pendientes);
                break;
            }

            int elegidoIdx = -1;
            for (int i = 0; i < pendientes.size(); i++) {
                String clave = claveArtistaPrincipal(pendientes.get(i).getArtista());
                int maxCupo = cupoMaximoArtistaTop12(
                        clave, claveArtistaActual, afinidadArtista, likesPorArtista,
                        segundosPorArtista, permitirDosDeArtistaPreferido, modoSintonia
                );
                if (conteoArtistaTop12.getOrDefault(clave, 0) < maxCupo && !clave.equals(ultimoArtista)) {
                    elegidoIdx = i;
                    break;
                }
            }
            if (elegidoIdx == -1) {
                for (int i = 0; i < pendientes.size(); i++) {
                    String clave = claveArtistaPrincipal(pendientes.get(i).getArtista());
                    int maxCupo = cupoMaximoArtistaTop12(
                            clave, claveArtistaActual, afinidadArtista, likesPorArtista,
                            segundosPorArtista, permitirDosDeArtistaPreferido, modoSintonia
                    );
                    if (conteoArtistaTop12.getOrDefault(clave, 0) < maxCupo) {
                        elegidoIdx = i;
                        break;
                    }
                }
            }

            if (elegidoIdx == -1) {
                // Todos los restantes en este grupo ya alcanzaron su cupo en el Top 12: diferirlos para después del Top 12
                diferidos.addAll(pendientes);
                break;
            }

            TrackEntity elegido = pendientes.remove(elegidoIdx);
            String claveElegido = claveArtistaPrincipal(elegido.getArtista());
            conteoArtistaTop12.merge(claveElegido, 1, Integer::sum);
            resultado.add(elegido);
            ultimoArtista = claveElegido;
        }

        return ultimoArtista;
    }

    private int cupoMaximoArtistaTop12(
            String claveArtista,
            String claveArtistaActual,
            Map<String, Integer> afinidadArtista,
            Map<String, Integer> likesPorArtista,
            Map<String, Long> segundosPorArtista,
            boolean permitirDosDeArtistaPreferido,
            String modoSintonia) {
        boolean esArtistaConocido = likesPorArtista.getOrDefault(claveArtista, 0) > 0
                || segundosPorArtista.getOrDefault(claveArtista, 0L) >= 60L
                || claveArtista.equals(claveArtistaActual);
        if ("CONOCIDAS".equals(modoSintonia) && esArtistaConocido) {
            return 3;
        }
        if (!permitirDosDeArtistaPreferido) {
            return 1;
        }
        if (claveArtista.equals(claveArtistaActual)
                || afinidadArtista.getOrDefault(claveArtista, 0) > 0
                || segundosPorArtista.getOrDefault(claveArtista, 0L) >= 180L) {
            return 2;
        }
        return 1;
    }

    private void sincronizarAfinidadExacta(
            UsuarioPerfilEntity perfil,
            List<TrackEntity> todos,
            Set<String> favoritosIds,
            Set<String> bloqueados) {
        Map<String, Categoria> catPorId = new HashMap<>();
        for (TrackEntity t : todos) {
            catPorId.put(t.getId(), t.getCategoria());
        }

        Map<Categoria, Integer> conteoExacto = new EnumMap<>(Categoria.class);
        for (Categoria c : Categoria.values()) {
            conteoExacto.put(c, 0);
        }
        for (String favId : favoritosIds) {
            if (bloqueados.contains(favId)) continue;
            Categoria c = catPorId.get(favId);
            if (c != null) {
                conteoExacto.merge(c, 2, Integer::sum);
            }
        }
        for (String disId : bloqueados) {
            Categoria c = catPorId.get(disId);
            if (c != null) {
                conteoExacto.merge(c, -2, Integer::sum);
            }
        }

        boolean cambio = false;
        for (Categoria c : Categoria.values()) {
            int deseado = Math.max(0, Math.min(100, conteoExacto.getOrDefault(c, 0)));
            int actualVal = perfil.obtenerAfinidad(c);
            if (actualVal != deseado) {
                perfil.ajustarAfinidad(c, deseado - actualVal);
                cambio = true;
            }
        }
        if (cambio) {
            perfilRepository.save(perfil);
        }
    }

    private Map<String, Integer> calcularAfinidadPorArtista(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones) {
        Map<String, String> artistaPorTrack = new HashMap<>();
        for (TrackEntity t : todos) {
            artistaPorTrack.put(t.getId(), claveArtistaPrincipal(t.getArtista()));
        }

        Map<String, Integer> mapa = new HashMap<>();
        Set<String> votosUnicos = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            String claveArtista = artistaPorTrack.get(inter.getTrackId());
            if (claveArtista == null) continue;
            if (!votosUnicos.add(inter.getTipo() + ":" + inter.getTrackId())) continue;
            if (inter.getTipo() == TipoVoto.LIKE) {
                mapa.merge(claveArtista, 3, Integer::sum);
            } else if (inter.getTipo() == TipoVoto.DISLIKE) {
                mapa.merge(claveArtista, -4, Integer::sum);
            }
        }
        return mapa;
    }

    private List<String> extraerArtistasFavoritos(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            List<TiempoEscuchaEntity> tiempos,
            Set<String> clavesCancionesBloqueadas,
            Set<String> artistasRechazadosNetos) {
        Map<String, String> nombreVisiblePorClave = new HashMap<>();
        Map<String, String> clavePorTrack = new HashMap<>();
        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(todos);
        for (TrackEntity t : todos) {
            String clave = claveArtistaPrincipal(t.getArtista());
            clavePorTrack.put(t.getId(), clave);
            nombreVisiblePorClave.putIfAbsent(clave, t.getArtista());
        }

        Map<String, Integer> puntajes = new HashMap<>();
        Set<String> votosUnicos = new HashSet<>();
        Set<String> tracksBloqueados = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() == TipoVoto.DISLIKE) {
                tracksBloqueados.add(inter.getTrackId());
            }
            String clave = clavePorTrack.get(inter.getTrackId());
            if (clave == null) continue;
            if (!votosUnicos.add(inter.getTipo() + ":" + inter.getTrackId())) continue;
            if (inter.getTipo() == TipoVoto.LIKE) {
                puntajes.merge(clave, 3, Integer::sum);
            } else if (inter.getTipo() == TipoVoto.DISLIKE) {
                puntajes.merge(clave, -3, Integer::sum);
            }
        }

        Map<String, Long> segundosPorArtista = new HashMap<>();
        for (TiempoEscuchaEntity te : tiempos) {
            TrackEntity track = tracksPorId.get(te.getTrackId());
            if (track == null || estaBloqueado(track, tracksBloqueados, clavesCancionesBloqueadas)) continue;
            String clave = clavePorTrack.get(te.getTrackId());
            if (clave == null || te.getSegundosEscuchados() <= 0) continue;
            segundosPorArtista.merge(clave, te.getSegundosEscuchados(), Long::sum);
        }

        for (Map.Entry<String, Long> entry : segundosPorArtista.entrySet()) {
            String clave = entry.getKey();
            if (puntajes.getOrDefault(clave, 0) < 0) continue;
            int bonoTiempo = (int) Math.min(entry.getValue() / 180L, 12L);
            if (bonoTiempo > 0) {
                puntajes.merge(clave, bonoTiempo, Integer::sum);
            }
        }

        return puntajes.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .filter(e -> !artistasRechazadosNetos.contains(e.getKey()))
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .map(e -> nombreVisiblePorClave.getOrDefault(e.getKey(), e.getKey()))
                .toList();
    }

    private List<Track> extraerFavoritos(
            List<TrackEntity> todos,
            Set<String> favoritosIds,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas) {
        Map<String, TrackEntity> porId = new HashMap<>();
        for (TrackEntity t : todos) {
            porId.put(t.getId(), t);
        }
        List<Track> resultado = new ArrayList<>();
        for (String id : favoritosIds) {
            TrackEntity entity = porId.get(id);
            if (entity != null && !estaBloqueado(entity, bloqueados, clavesCancionesBloqueadas)) {
                resultado.add(toDto(entity));
            }
        }
        return resultado;
    }

    private List<String> extraerTitulosFavoritosRecientes(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas,
            Set<String> artistasRechazadosNetos,
            Categoria estiloObjetivo,
            int max) {
        Map<String, TrackEntity> porId = mapearTracksPorId(todos);
        List<String> mismoEstilo = new ArrayList<>();
        List<String> otrosEstilos = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            if (!vistos.add(inter.getTrackId())) continue;
            TrackEntity track = porId.get(inter.getTrackId());
            if (track == null || estaBloqueado(track, bloqueados, clavesCancionesBloqueadas)) continue;
            if (artistasRechazadosNetos.contains(claveArtistaPrincipal(track.getArtista()))) continue;
            String texto = track.getArtista() + " - " + track.getTitulo();
            if (estiloObjetivo == null || track.getCategoria() == estiloObjetivo) {
                mismoEstilo.add(texto);
            } else {
                otrosEstilos.add(texto);
            }
        }
        if (estiloObjetivo != null && mismoEstilo.size() >= 3) {
            return mismoEstilo.stream().limit(max).toList();
        }
        List<String> combinado = new ArrayList<>(mismoEstilo);
        combinado.addAll(otrosEstilos);
        return combinado.stream().limit(max).toList();
    }

    private List<String> extraerEvitarParaIa(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            int max) {
        Map<String, TrackEntity> porId = mapearTracksPorId(todos);
        List<String> evitar = new ArrayList<>();
        Set<String> clavesVistas = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.DISLIKE) continue;
            TrackEntity track = porId.get(inter.getTrackId());
            if (track == null) continue;
            String clave = YouTubeDiscoveryService.claveCancionNormalizada(track.getArtista(), track.getTitulo());
            if (clavesVistas.add(clave)) {
                evitar.add(track.getArtista() + " - " + track.getTitulo());
                if (evitar.size() >= max) break;
            }
        }
        return evitar;
    }

    private List<YouTubeDiscoveryService.ArtistaSemilla> extraerSemillasContextuales(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            List<TiempoEscuchaEntity> tiempos,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas,
            Set<String> artistasRechazadosNetos,
            TrackEntity actualTrack,
            Categoria estiloObjetivo) {
        Map<String, TrackEntity> porId = mapearTracksPorId(todos);

        Map<String, YouTubeDiscoveryService.ArtistaSemilla> semillas = new LinkedHashMap<>();

        // Semilla #1: la canción que está sonando ahora mismo (fidelidad inmediata a lo que escuchás)
        if (actualTrack != null
                && !estaBloqueado(actualTrack, bloqueados, clavesCancionesBloqueadas)
                && !artistasRechazadosNetos.contains(claveArtistaPrincipal(actualTrack.getArtista()))
                && (estiloObjetivo == null || actualTrack.getCategoria() == estiloObjetivo)) {
            semillas.put(
                    claveArtistaPrincipal(actualTrack.getArtista()),
                    new YouTubeDiscoveryService.ArtistaSemilla(actualTrack.getArtista(), actualTrack.getCategoria())
            );
        }

        // Semillas siguientes: tus Me gusta de ese mismo estilo
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            TrackEntity track = porId.get(inter.getTrackId());
            if (track == null || estaBloqueado(track, bloqueados, clavesCancionesBloqueadas)) continue;
            if (estiloObjetivo != null && track.getCategoria() != estiloObjetivo) continue;

            String clave = claveArtistaPrincipal(track.getArtista());
            if (artistasRechazadosNetos.contains(clave)) continue;
            semillas.putIfAbsent(clave, new YouTubeDiscoveryService.ArtistaSemilla(track.getArtista(), track.getCategoria()));
            if (semillas.size() >= 6) break;
        }

        // Completar hasta 6 semillas con artistas más escuchados (>= 60s) del mismo estilo
        if (semillas.size() < 6) {
            Map<String, Long> segundosPorArtistaEstilo = new HashMap<>();
            Map<String, YouTubeDiscoveryService.ArtistaSemilla> semillaPorArtista = new HashMap<>();
            for (TiempoEscuchaEntity te : tiempos) {
                if (te.getSegundosEscuchados() <= 0) continue;
                TrackEntity track = porId.get(te.getTrackId());
                if (track == null || estaBloqueado(track, bloqueados, clavesCancionesBloqueadas)) continue;
                if (estiloObjetivo != null && track.getCategoria() != estiloObjetivo) continue;
                String clave = claveArtistaPrincipal(track.getArtista());
                if (artistasRechazadosNetos.contains(clave)) continue;
                segundosPorArtistaEstilo.merge(clave, te.getSegundosEscuchados(), Long::sum);
                semillaPorArtista.putIfAbsent(
                        clave,
                        new YouTubeDiscoveryService.ArtistaSemilla(track.getArtista(), track.getCategoria())
                );
            }

            List<Map.Entry<String, Long>> ordenadosEscucha = segundosPorArtistaEstilo.entrySet().stream()
                    .filter(e -> e.getValue() >= 60L)
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .toList();
            for (Map.Entry<String, Long> entry : ordenadosEscucha) {
                semillas.putIfAbsent(entry.getKey(), semillaPorArtista.get(entry.getKey()));
                if (semillas.size() >= 6) break;
            }
        }

        if (semillas.isEmpty()) {
            for (InteraccionEntity inter : interacciones) {
                if (inter.getTipo() != TipoVoto.LIKE) continue;
                TrackEntity track = porId.get(inter.getTrackId());
                if (track == null || estaBloqueado(track, bloqueados, clavesCancionesBloqueadas)) continue;
                String clave = claveArtistaPrincipal(track.getArtista());
                if (artistasRechazadosNetos.contains(clave)) continue;
                semillas.putIfAbsent(
                        clave,
                        new YouTubeDiscoveryService.ArtistaSemilla(track.getArtista(), track.getCategoria())
                );
                if (semillas.size() >= 4) break;
            }
        }

        return new ArrayList<>(semillas.values());
    }

    private Map<Categoria, Integer> calcularBonoRecientePorCategoria(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones) {
        Map<String, Categoria> catPorTrack = new HashMap<>();
        for (TrackEntity t : todos) {
            catPorTrack.put(t.getId(), t.getCategoria());
        }

        Map<Categoria, Integer> bono = new EnumMap<>(Categoria.class);
        int contados = 0;
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            Categoria cat = catPorTrack.get(inter.getTrackId());
            if (cat == null) continue;
            bono.merge(cat, 18, (a, b) -> Math.min(54, a + b));
            contados++;
            if (contados >= 6) break;
        }
        return bono;
    }

    static String claveArtistaPrincipal(String artista) {
        if (artista == null || artista.isBlank()) return "varios";
        String norm = YouTubeDiscoveryService.limpiarNombreCanalOArtista(artista)
                .toLowerCase(Locale.ROOT)
                .trim();
        for (String sep : new String[]{",", " x ", " feat", " ft.", " & ", " / "}) {
            int idx = norm.indexOf(sep);
            if (idx > 0) {
                norm = norm.substring(0, idx).trim();
            }
        }
        return norm;
    }

    private int calcularPuntaje(
            TrackEntity track,
            UsuarioPerfilEntity perfil,
            String idActual,
            Categoria estiloActivo,
            boolean sinFiltroExplicito,
            String claveArtistaActual,
            Map<String, Integer> afinidadArtista,
            Map<Categoria, Integer> bonoRecienteCat,
            Map<String, Long> segundosPorArtista,
            Map<Categoria, Long> segundosPorCat,
            Map<String, Integer> completadasPorArtista,
            Set<String> artistasSesionReciente,
            Map<String, Instant> ultimaEscuchaPorTrack,
            Map<String, Long> segundosPorTrack,
            Map<String, Integer> reproduccionesPorTrack,
            Map<String, Integer> dislikesPorArtista,
            Map<String, Integer> likesPorArtista,
            Map<String, Integer> skipsPorArtista,
            Map<String, Integer> quickSkipsPorArtista,
            Map<String, Instant> ultimoDislikePorArtista,
            Map<String, Instant> ultimoSkipPorTrack,
            Set<String> artistasRechazadosNetos,
            Set<String> vistos,
            Map<String, Integer> impresionesUsuario,
            Set<String> recienAgregadosIds,
            Set<String> rotarIds,
            String modoSintonia,
            Instant ahora,
            boolean aplicarVariacionViva) {

        String claveArtista = claveArtistaPrincipal(track.getArtista());
        int bonoEstiloActivo = 0;
        if (estiloActivo != null && track.getCategoria() == estiloActivo) {
            bonoEstiloActivo = 1400;
        } else if (sinFiltroExplicito
                && estiloActivo != null
                && YouTubeDiscoveryService.esFamiliaNocturna(estiloActivo)
                && YouTubeDiscoveryService.esFamiliaNocturna(track.getCategoria())) {
            bonoEstiloActivo = 950;
        }
        int bonoMismoArtista = (claveArtistaActual != null && claveArtistaActual.equals(claveArtista)) ? 260 : 0;

        // 1. Grafo de Co-visitación y Contexto (YouTube Music Automix + Gemini IA + Deezer de la misma semilla)
        int bonoContextoCurado = 0;
        String etLower = track.getEtiqueta() == null ? "" : track.getEtiqueta().toLowerCase(Locale.ROOT).trim();
        if (etLower.startsWith("gemini ia")) {
            bonoContextoCurado += (claveArtistaActual != null && !claveArtistaActual.isBlank()) ? 580 : 220;
        } else if (etLower.startsWith("youtube mix")) {
            if (claveArtistaActual != null && !claveArtistaActual.isBlank() && etLower.contains(claveArtistaActual)) {
                bonoContextoCurado += 560;
            } else if (mencionaArtistaDeSesionOAfin(etLower, artistasSesionReciente, afinidadArtista, segundosPorArtista)) {
                bonoContextoCurado += 350;
            } else {
                bonoContextoCurado += 240;
            }
        } else if (claveArtistaActual != null && !claveArtistaActual.isBlank()) {
            if (etLower.startsWith("más de ") || etLower.startsWith("porque escuchás ") || etLower.startsWith("similar a ")) {
                if (etLower.contains(claveArtistaActual)) {
                    bonoContextoCurado += etLower.startsWith("más de ") ? 340 : 310;
                } else {
                    // Evitar que semillas viejas distintas (ej. Miley Cyrus o Feid) tapen la onda del artista actual
                    bonoContextoCurado -= 220;
                }
            }
        }

        // 2. Vector de Contexto de Sesión Corta (últimos 45 min)
        int bonoSesionReciente = (!artistasRechazadosNetos.contains(claveArtista)
                && artistasSesionReciente.contains(claveArtista)) ? 180 : 0;

        // 3. Watch-Time esperado + tasa de finalización
        int pesoCategoria = perfil.obtenerAfinidad(track.getCategoria()) * 5;
        int pesoReciente = bonoRecienteCat.getOrDefault(track.getCategoria(), 0);
        int pesoArtista = Math.min(afinidadArtista.getOrDefault(claveArtista, 0), 24) * 6;
        int bonoTiempoArtista = (int) Math.min(segundosPorArtista.getOrDefault(claveArtista, 0L) / 60L, 40L) * 7
                + Math.min(completadasPorArtista.getOrDefault(claveArtista, 0), 4) * 45;
        int bonoTiempoCategoria = (int) Math.min(segundosPorCat.getOrDefault(track.getCategoria(), 0L) / 60L, 60L) * 2;
        int penalizacionRecienEscuchada = 0;
        boolean esActual = idActual != null && idActual.equals(track.getId());
        if (!esActual && (segundosPorTrack.getOrDefault(track.getId(), 0L) >= 60L
                || reproduccionesPorTrack.getOrDefault(track.getId(), 0) > 0)) {
            Instant ultima = ultimaEscuchaPorTrack.get(track.getId());
            if (ultima != null && Duration.between(ultima, ahora).toMinutes() < 45) {
                penalizacionRecienEscuchada = -650;
            }
        }

        int penalizacionArtistaRechazado = artistasRechazadosNetos.contains(claveArtista) ? -2400 : 0;
        int penalizacionEtiquetaRechazada = 0;
        if (!artistasRechazadosNetos.isEmpty() && !etLower.isEmpty()) {
            String normEtiqueta = " " + YouTubeDiscoveryService.normalizarBusqueda(track.getEtiqueta()) + " ";
            for (String rechazado : artistasRechazadosNetos) {
                String normRech = YouTubeDiscoveryService.normalizarBusqueda(rechazado);
                if (!normRech.isEmpty() && normEtiqueta.contains(" " + normRech + " ")) {
                    penalizacionEtiquetaRechazada = -1100;
                    break;
                }
            }
        }

        int penalizacionEnfriamiento = 0;
        if (dislikesPorArtista.getOrDefault(claveArtista, 0) > 0
                && likesPorArtista.getOrDefault(claveArtista, 0) > 0) {
            Instant ultimoDislike = ultimoDislikePorArtista.get(claveArtista);
            if (ultimoDislike != null && Duration.between(ultimoDislike, ahora).toMinutes() < 30) {
                penalizacionEnfriamiento = -380;
            }
        }

        int penalizacionFatigaSkips = 0;
        if (skipsPorArtista.getOrDefault(claveArtista, 0) >= 3
                && likesPorArtista.getOrDefault(claveArtista, 0) == 0
                && segundosPorArtista.getOrDefault(claveArtista, 0L) < 45L) {
            penalizacionFatigaSkips = -300;
        }

        // 4. Quick-Skip por Artista (< 20s bounce)
        int penalizacionQuickSkips = 0;
        if (quickSkipsPorArtista.getOrDefault(claveArtista, 0) >= 2
                && likesPorArtista.getOrDefault(claveArtista, 0) == 0
                && segundosPorArtista.getOrDefault(claveArtista, 0L) < 45L) {
            penalizacionQuickSkips = -420;
        }

        // 5. Corrección de sesgo de posición / fatiga de impresiones en Top 12
        int imp = impresionesUsuario.getOrDefault(track.getId(), 0);
        int penalizacionFatigaImpresion = imp >= 3 ? -80 * Math.min(imp - 2, 8) : 0;

        // 6. Modos de sintonía (CONOCIDAS / DESCUBRIR / EQUILIBRADO)
        int bonoSintonia = 0;
        if ("CONOCIDAS".equals(modoSintonia)) {
            boolean conocida = likesPorArtista.getOrDefault(claveArtista, 0) > 0
                    || segundosPorArtista.getOrDefault(claveArtista, 0L) >= 60L
                    || (claveArtistaActual != null && claveArtistaActual.equals(claveArtista));
            if (conocida) {
                bonoSintonia = 750;
            }
        } else if ("DESCUBRIR".equals(modoSintonia)) {
            boolean yaConocido = likesPorArtista.getOrDefault(claveArtista, 0) > 0
                    || (claveArtistaActual != null && claveArtistaActual.equals(claveArtista));
            if (yaConocido) {
                bonoSintonia = -950;
            }
        }

        // 4b. Decaimiento temporal de SKIP
        int penalizacionSkip = 0;
        Instant ultimoSkip = ultimoSkipPorTrack.get(track.getId());
        if (ultimoSkip != null) {
            long minutosDesdeSkip = Math.max(0L, Duration.between(ultimoSkip, ahora).toMinutes());
            if (minutosDesdeSkip < 120L) {
                penalizacionSkip = -3500;
            } else if (minutosDesdeSkip < 1440L) {
                penalizacionSkip = -950;
            } else if (segundosPorTrack.getOrDefault(track.getId(), 0L) < 20L) {
                penalizacionSkip = -220;
            }
        } else if (vistos.contains(track.getId())) {
            penalizacionSkip = -3500;
        }

        int bonoFrescura = calcularBonoFrescura(track.getCreadoEn(), ahora);
        int bonoLoteNuevo = recienAgregadosIds.contains(track.getId()) ? 320 : 0;
        int variacionViva = aplicarVariacionViva ? ThreadLocalRandom.current().nextInt(0, 36) : 0;
        int penalizacionRotacion = rotarIds.contains(track.getId()) ? -950 : 0;

        return track.getPuntajeBase()
                + bonoEstiloActivo
                + bonoMismoArtista
                + bonoContextoCurado
                + bonoSesionReciente
                + pesoCategoria
                + pesoReciente
                + pesoArtista
                + bonoTiempoArtista
                + bonoTiempoCategoria
                + penalizacionRecienEscuchada
                + penalizacionArtistaRechazado
                + penalizacionEtiquetaRechazada
                + penalizacionEnfriamiento
                + penalizacionFatigaSkips
                + penalizacionQuickSkips
                + penalizacionFatigaImpresion
                + bonoSintonia
                + bonoFrescura
                + bonoLoteNuevo
                + variacionViva
                + penalizacionRotacion
                + penalizacionSkip;
    }

    private boolean mencionaArtistaDeSesionOAfin(
            String etLower,
            Set<String> artistasSesionReciente,
            Map<String, Integer> afinidadArtista,
            Map<String, Long> segundosPorArtista) {
        if (etLower == null || etLower.isBlank()) return false;
        for (String art : artistasSesionReciente) {
            if (art != null && !art.isBlank() && etLower.contains(art)) {
                return true;
            }
        }
        for (Map.Entry<String, Integer> e : afinidadArtista.entrySet()) {
            if (e.getValue() > 0 && e.getKey() != null && !e.getKey().isBlank() && etLower.contains(e.getKey())) {
                return true;
            }
        }
        for (Map.Entry<String, Long> e : segundosPorArtista.entrySet()) {
            if (e.getValue() >= 60L && e.getKey() != null && !e.getKey().isBlank() && etLower.contains(e.getKey())) {
                return true;
            }
        }
        return false;
    }

    private InteraccionesUsuarioResumen resumirInteracciones(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones) {
        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(todos);
        Set<String> bloqueadosIds = new HashSet<>();
        Set<String> clavesCancionesBloqueadas = new HashSet<>();
        Set<String> vistosIds = new HashSet<>();
        Set<String> favoritosIds = new LinkedHashSet<>();
        Map<String, Integer> dislikesPorArtista = new HashMap<>();
        Map<String, Integer> likesPorArtista = new HashMap<>();
        Map<String, Integer> skipsPorArtista = new HashMap<>();
        Map<String, Instant> ultimoDislikePorArtista = new HashMap<>();
        Map<String, Instant> ultimoSkipPorTrack = new HashMap<>();
        Set<String> votosUnicos = new HashSet<>();

        for (InteraccionEntity inter : interacciones) {
            TrackEntity track = tracksPorId.get(inter.getTrackId());
            String claveArtista = track != null ? claveArtistaPrincipal(track.getArtista()) : null;
            switch (inter.getTipo()) {
                case DISLIKE -> {
                    bloqueadosIds.add(inter.getTrackId());
                    if (track != null) {
                        clavesCancionesBloqueadas.add(
                                YouTubeDiscoveryService.claveCancionNormalizada(track.getArtista(), track.getTitulo())
                        );
                    }
                    if (claveArtista != null) {
                        if (votosUnicos.add("DISLIKE:" + inter.getTrackId())) {
                            dislikesPorArtista.merge(claveArtista, 1, Integer::sum);
                        }
                        if (inter.getCreadoEn() != null) {
                            ultimoDislikePorArtista.merge(
                                    claveArtista,
                                    inter.getCreadoEn(),
                                    (a, b) -> a.isAfter(b) ? a : b
                            );
                        }
                    }
                }
                case LIKE -> {
                    favoritosIds.add(inter.getTrackId());
                    if (claveArtista != null && votosUnicos.add("LIKE:" + inter.getTrackId())) {
                        likesPorArtista.merge(claveArtista, 1, Integer::sum);
                    }
                }
                case SKIP -> {
                    vistosIds.add(inter.getTrackId());
                    if (inter.getCreadoEn() != null) {
                        ultimoSkipPorTrack.merge(
                                inter.getTrackId(),
                                inter.getCreadoEn(),
                                (a, b) -> a.isAfter(b) ? a : b
                        );
                    }
                    if (claveArtista != null) {
                        skipsPorArtista.merge(claveArtista, 1, Integer::sum);
                    }
                }
                case UNLIKE -> {
                    // No se persisten filas UNLIKE; se eliminan las filas LIKE existentes
                }
            }
        }
        return new InteraccionesUsuarioResumen(
                bloqueadosIds,
                clavesCancionesBloqueadas,
                vistosIds,
                favoritosIds,
                dislikesPorArtista,
                likesPorArtista,
                skipsPorArtista,
                ultimoDislikePorArtista,
                ultimoSkipPorTrack
        );
    }

    private static boolean estaBloqueado(
            TrackEntity track,
            Set<String> bloqueadosIds,
            Set<String> clavesCancionesBloqueadas) {
        if (track == null) return true;
        if (bloqueadosIds.contains(track.getId())) return true;
        return clavesCancionesBloqueadas.contains(
                YouTubeDiscoveryService.claveCancionNormalizada(track.getArtista(), track.getTitulo())
        );
    }

    private Map<String, Long> calcularSegundosPorArtista(
            List<TiempoEscuchaEntity> tiempos,
            Map<String, TrackEntity> tracksPorId,
            Set<String> bloqueadosIds,
            Set<String> clavesCancionesBloqueadas) {
        Map<String, Long> segundosPorArtista = new HashMap<>();
        for (TiempoEscuchaEntity te : tiempos) {
            if (te.getSegundosEscuchados() <= 0) continue;
            TrackEntity track = tracksPorId.get(te.getTrackId());
            if (track == null || estaBloqueado(track, bloqueadosIds, clavesCancionesBloqueadas)) continue;
            segundosPorArtista.merge(claveArtistaPrincipal(track.getArtista()), te.getSegundosEscuchados(), Long::sum);
        }
        return segundosPorArtista;
    }

    private Set<String> calcularArtistasRechazadosNetos(
            Map<String, Integer> dislikesPorArtista,
            Map<String, Integer> likesPorArtista,
            Map<String, Long> segundosPorArtista) {
        Set<String> rechazados = new HashSet<>();
        for (Map.Entry<String, Integer> entry : dislikesPorArtista.entrySet()) {
            String artista = entry.getKey();
            if (entry.getValue() > 0
                    && likesPorArtista.getOrDefault(artista, 0) == 0
                    && segundosPorArtista.getOrDefault(artista, 0L) < 90L) {
                rechazados.add(artista);
            }
        }
        return rechazados;
    }

    private TrackEntity elegirMejorVersionTrack(TrackEntity a, TrackEntity b) {
        return puntajeCalidadVersion(b) > puntajeCalidadVersion(a) ? b : a;
    }

    private int puntajeCalidadVersion(TrackEntity track) {
        String titulo = track.getTitulo() == null ? "" : track.getTitulo().toLowerCase(Locale.ROOT);
        String canal = track.getCanal() == null ? "" : track.getCanal().toLowerCase(Locale.ROOT);
        int score = track.getPuntajeBase();
        if (titulo.contains("official") || titulo.contains("oficial")) {
            score += 100;
        }
        if (canal.contains("vevo") || canal.contains("official")) {
            score += 60;
        }
        return score;
    }

    private record InteraccionesUsuarioResumen(
            Set<String> bloqueadosIds,
            Set<String> clavesCancionesBloqueadas,
            Set<String> vistosIds,
            Set<String> favoritosIds,
            Map<String, Integer> dislikesPorArtista,
            Map<String, Integer> likesPorArtista,
            Map<String, Integer> skipsPorArtista,
            Map<String, Instant> ultimoDislikePorArtista,
            Map<String, Instant> ultimoSkipPorTrack
    ) {}

    private Map<String, TrackEntity> mapearTracksPorId(List<TrackEntity> todos) {
        Map<String, TrackEntity> mapa = new HashMap<>(todos.size());
        for (TrackEntity t : todos) {
            mapa.put(t.getId(), t);
        }
        return mapa;
    }

    private List<TrackEscuchadaDto> construirTopEscuchadas(
            List<TiempoEscuchaEntity> tiempos,
            Map<String, TrackEntity> tracksPorId,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas,
            int limite) {
        return tiempos.stream()
                .filter(te -> te.getSegundosEscuchados() > 0)
                .filter(te -> tracksPorId.containsKey(te.getTrackId()))
                .filter(te -> !estaBloqueado(tracksPorId.get(te.getTrackId()), bloqueados, clavesCancionesBloqueadas))
                .sorted(Comparator.comparingLong(TiempoEscuchaEntity::getSegundosEscuchados).reversed())
                .limit(limite)
                .map(te -> toTrackEscuchadaDto(tracksPorId.get(te.getTrackId()), te))
                .toList();
    }

    private List<String> extraerTopCancionesEscuchadasTexto(
            List<TrackEntity> todos,
            List<TiempoEscuchaEntity> tiempos,
            Set<String> bloqueados,
            Set<String> clavesCancionesBloqueadas,
            Categoria estiloObjetivo,
            int limite) {
        Map<String, TrackEntity> porId = mapearTracksPorId(todos);
        List<String> mismoEstilo = new ArrayList<>();
        List<String> otrosEstilos = new ArrayList<>();
        List<TiempoEscuchaEntity> ordenados = tiempos.stream()
                .filter(te -> te.getSegundosEscuchados() >= 30)
                .filter(te -> porId.containsKey(te.getTrackId()))
                .filter(te -> !estaBloqueado(porId.get(te.getTrackId()), bloqueados, clavesCancionesBloqueadas))
                .sorted(Comparator.comparingLong(TiempoEscuchaEntity::getSegundosEscuchados).reversed())
                .toList();

        for (TiempoEscuchaEntity te : ordenados) {
            TrackEntity t = porId.get(te.getTrackId());
            long minutos = Math.max(1L, te.getSegundosEscuchados() / 60L);
            String texto = t.getArtista() + " - " + t.getTitulo() + " (" + minutos + " min)";
            if (estiloObjetivo == null || t.getCategoria() == estiloObjetivo) {
                mismoEstilo.add(texto);
            } else {
                otrosEstilos.add(texto);
            }
        }
        if (estiloObjetivo != null && mismoEstilo.size() >= 3) {
            return mismoEstilo.stream().limit(limite).toList();
        }
        List<String> combinado = new ArrayList<>(mismoEstilo);
        combinado.addAll(otrosEstilos);
        return combinado.stream().limit(limite).toList();
    }

    private TrackEscuchadaDto toTrackEscuchadaDto(TrackEntity track, TiempoEscuchaEntity registro) {
        return new TrackEscuchadaDto(
                track.getId(),
                track.getTitulo(),
                track.getArtista(),
                track.getYoutubeId(),
                registro.getSegundosEscuchados(),
                registro.getReproducciones(),
                track.getCategoria()
        );
    }

    private int calcularBonoFrescura(Instant creadoEn, Instant ahora) {
        if (creadoEn == null) return 0;
        long minutos = Duration.between(creadoEn, ahora).toMinutes();
        if (minutos < 20) return 45;
        if (minutos < 180) return 22;
        if (minutos < 1440) return 10;
        return 0;
    }

    private Map<Categoria, Integer> mapaAfinidad(UsuarioPerfilEntity perfil) {
        Map<Categoria, Integer> map = new EnumMap<>(Categoria.class);
        for (Categoria c : Categoria.values()) {
            map.put(c, perfil.obtenerAfinidad(c));
        }
        return Map.copyOf(map);
    }

    private Track toDto(TrackEntity entity) {
        return new Track(
                entity.getId(),
                entity.getYoutubeId(),
                entity.getTitulo(),
                entity.getArtista(),
                entity.getCanal(),
                entity.getCategoria(),
                formatearMotivoRecomendacion(entity),
                entity.getPuntajeBase()
        );
    }

    private String formatearMotivoRecomendacion(TrackEntity entity) {
        String et = entity.getEtiqueta() == null ? "" : entity.getEtiqueta().trim();
        if ("USUARIO".equalsIgnoreCase(entity.getOrigen()) || et.equalsIgnoreCase("Tu música")) {
            return "Agregado por vos";
        }
        if ("YOUTUBE_OAUTH".equalsIgnoreCase(entity.getOrigen()) || et.equalsIgnoreCase("Tu cuenta de YouTube")) {
            return "De tus Me gusta de YouTube";
        }
        if (et.startsWith("Gemini IA") || et.startsWith("YouTube Mix")) {
            return et;
        }
        if (et.startsWith("Más de ") || et.startsWith("Porque escuchás ") || et.startsWith("Similar a ") || et.startsWith("Basado en ")) {
            return et;
        }
        if (et.startsWith("Para vos · ")) {
            return "Porque escuchás " + et.substring("Para vos · ".length());
        }
        if (et.startsWith("Nuevo estilo")) {
            return et.replace("Nuevo estilo", "Joyita nueva");
        }
        if (et.equalsIgnoreCase("Búsqueda")) {
            return "Resultado de búsqueda";
        }
        return "Ideal para tu gusto · " + nombreCategoriaAmigable(entity.getCategoria());
    }

    private String nombreCategoriaAmigable(Categoria cat) {
        if (cat == null) return "Mix";
        return switch (cat) {
            case POP -> "Pop";
            case MIX_URBANO -> "Urbano & R&B";
            case SYNTH_PHONK -> "Synthwave";
            case DRIFT_PHONK -> "Drift & Autos";
            case PHONK_HOUSE -> "House & Energía";
            case DARK_PHONK -> "Bass Oscuro";
        };
    }

    static String extraerYoutubeId(String entrada) {
        if (RAW_ID_PATTERN.matcher(entrada).matches()) {
            return entrada;
        }
        Matcher matcher = YOUTUBE_ID_PATTERN.matcher(entrada);
        if (matcher.find()) {
            return matcher.group(1);
        }
        throw new IllegalArgumentException("Enlace o ID de YouTube no válido");
    }

    private record OEmbedResponse(String title, String author_name) {}
}
