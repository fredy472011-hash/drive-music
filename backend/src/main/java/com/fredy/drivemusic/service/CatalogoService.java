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
        ejecutarSqlSeguro("UPDATE tracks SET categoria = 'POP' WHERE (LOWER(artista) LIKE '%michael jackson%' OR LOWER(artista) LIKE '%lady gaga%' OR LOWER(artista) LIKE '%kehlani%' OR LOWER(artista) LIKE '%miguel%' OR LOWER(artista) LIKE '%the weeknd%' OR LOWER(artista) LIKE '%dua lipa%') AND categoria = 'DRIFT_PHONK'");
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
                    OR LOWER(titulo) LIKE '%son of man%'
                    OR LOWER(titulo) LIKE '%greatest hits mix%'
                    OR LOWER(titulo) LIKE '%top 20 songs%'
                    OR LOWER(titulo) LIKE '%start studying now%'
                    OR LOWER(titulo) LIKE '%fireplace%'
                    OR LOWER(titulo) LIKE '%el hombre del saco%'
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
        Set<String> bloqueados = new HashSet<>();
        for (InteraccionEntity inter : interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(usuarioId)) {
            if (inter.getTipo() == TipoVoto.DISLIKE) {
                bloqueados.add(inter.getTrackId());
            }
        }

        return trackRepository.findAll().stream()
                .filter(t -> !bloqueados.contains(t.getId()))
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
        Set<String> bloqueados = new HashSet<>();
        for (InteraccionEntity inter : interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(usuarioId)) {
            if (inter.getTipo() == TipoVoto.DISLIKE) {
                bloqueados.add(inter.getTrackId());
            }
        }
        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(trackRepository.findAll());
        List<TiempoEscuchaEntity> tiempos = tiempoEscuchaRepository.findByUsuarioIdOrderBySegundosEscuchadosDesc(usuarioId);
        return construirTopEscuchadas(tiempos, tracksPorId, bloqueados, 10);
    }

    @Transactional
    public EstadoRecomendacion obtenerEstado(String usuarioId, Categoria filtro, String actualId) {
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        return construirEstado(perfil, filtro, actualId, null);
    }

    @Transactional
    public EstadoRecomendacion registrarVoto(
            String usuarioId,
            String trackId,
            TipoVoto tipo,
            Categoria filtro,
            String actualId) {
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
                return construirEstado(perfil, filtro, sonandoId, null);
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
                return construirEstado(perfil, filtro, sonandoId, null);
            }
            case DISLIKE -> {
                interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), TipoVoto.DISLIKE));
                perfil.ajustarAfinidad(track.getCategoria(), -2);
                perfilRepository.save(perfil);
                if (!sonandoId.equals(trackId)) {
                    return construirEstado(perfil, filtro, sonandoId, null);
                }
                return construirEstado(perfil, filtro, null, trackId);
            }
            case SKIP -> {
                interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), TipoVoto.SKIP));
                return construirEstado(perfil, filtro, null, trackId);
            }
        }
        return construirEstado(perfil, filtro, sonandoId, null);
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
        return descubrirNuevos(usuarioId, filtro, consulta, null, null);
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(String usuarioId, Categoria filtro, String consulta, String actualId) {
        return descubrirNuevos(usuarioId, filtro, consulta, actualId, null);
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(
            String usuarioId,
            Categoria filtro,
            String consulta,
            String actualId,
            String rotarIdsCsv) {
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        List<TrackEntity> todos = new ArrayList<>(trackRepository.findAll());
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());
        List<TiempoEscuchaEntity> tiempos = tiempoEscuchaRepository.findByUsuarioIdOrderBySegundosEscuchadosDesc(perfil.getId());

        Set<String> bloqueados = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() == TipoVoto.DISLIKE) {
                bloqueados.add(inter.getTrackId());
            }
        }

        TrackEntity actualTrack = resolverTrackPorId(todos, actualId, bloqueados);
        List<String> artistasFavoritos = extraerArtistasFavoritos(todos, interacciones, tiempos);
        List<String> ultimasCancionesFav = extraerTitulosFavoritosRecientes(todos, interacciones, 10);
        List<String> topCancionesEscuchadas = extraerTopCancionesEscuchadasTexto(todos, tiempos, bloqueados, 5);

        boolean esBusqueda = consulta != null && !consulta.isBlank();
        Categoria filtroEfectivo = (!esBusqueda && filtro == null && actualTrack != null)
                ? actualTrack.getCategoria()
                : filtro;

        List<YouTubeDiscoveryService.ArtistaSemilla> semillas = extraerSemillasContextuales(
                todos,
                interacciones,
                tiempos,
                bloqueados,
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
                if (bloqueados.contains(t.getId())) continue;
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
                TrackEntity existente = trackRepository.findByYoutubeId(candidato.getYoutubeId()).orElse(null);
                if (existente != null) {
                    if (!bloqueados.contains(existente.getId()) && youtubeIdsIncluidos.add(existente.getYoutubeId())) {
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
            var resultado = discoveryService.descubrirContextual(
                    filtroEfectivo,
                    semillas,
                    null,
                    actualTrack != null ? actualTrack.getArtista() : null,
                    actualTrack != null ? actualTrack.getTitulo() : null,
                    artistasFavoritos,
                    ultimasCancionesFav,
                    topCancionesEscuchadas
            );
            fuente = resultado.fuente();
            Set<String> vistosEnLote = new HashSet<>();
            for (TrackEntity candidato : resultado.candidatos()) {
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
                esBusqueda ? Set.of() : rotarIds
        );
        return new DescubrirResponse(agregados, fuente, estado, resultadosBusqueda);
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

    private TrackEntity resolverTrackPorId(List<TrackEntity> todos, String id, Set<String> bloqueados) {
        if (id == null || id.isBlank() || bloqueados.contains(id)) return null;
        for (TrackEntity t : todos) {
            if (t.getId().equals(id)) {
                return t;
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
        return construirEstado(perfil, filtro, actualId, excluirId, Set.of(), Set.of());
    }

    private EstadoRecomendacion construirEstado(
            UsuarioPerfilEntity perfil,
            Categoria filtro,
            String actualId,
            String excluirId,
            Set<String> recienAgregadosIds,
            Set<String> rotarIds) {

        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());
        Set<String> bloqueados = new HashSet<>();
        Set<String> vistos = new HashSet<>();
        Set<String> favoritosIds = new LinkedHashSet<>();

        for (InteraccionEntity inter : interacciones) {
            switch (inter.getTipo()) {
                case DISLIKE -> bloqueados.add(inter.getTrackId());
                case LIKE -> favoritosIds.add(inter.getTrackId());
                case SKIP -> vistos.add(inter.getTrackId());
                case UNLIKE -> {
                    // No se persisten filas UNLIKE; se eliminan las filas LIKE existentes
                }
            }
        }

        List<TrackEntity> todos = trackRepository.findAll();
        sincronizarAfinidadExacta(perfil, todos, favoritosIds, bloqueados);

        List<TiempoEscuchaEntity> tiempos = tiempoEscuchaRepository.findByUsuarioIdOrderBySegundosEscuchadosDesc(perfil.getId());
        Map<String, TrackEntity> tracksPorId = mapearTracksPorId(todos);
        Map<String, Long> segundosPorArtista = new HashMap<>();
        Map<Categoria, Long> segundosPorCat = new EnumMap<>(Categoria.class);
        Map<String, Instant> ultimaEscuchaPorTrack = new HashMap<>();
        Map<String, Long> segundosPorTrack = new HashMap<>();
        long segundosTotales = 0L;

        for (TiempoEscuchaEntity te : tiempos) {
            if (bloqueados.contains(te.getTrackId())) continue;
            TrackEntity track = tracksPorId.get(te.getTrackId());
            if (track == null) continue;
            long seg = te.getSegundosEscuchados();
            if (seg > 0) {
                segundosTotales += seg;
                segundosPorTrack.put(track.getId(), seg);
                segundosPorArtista.merge(claveArtistaPrincipal(track.getArtista()), seg, Long::sum);
                segundosPorCat.merge(track.getCategoria(), seg, Long::sum);
            }
            if (te.getUltimaEscucha() != null) {
                ultimaEscuchaPorTrack.put(track.getId(), te.getUltimaEscucha());
            }
        }

        List<TrackEscuchadaDto> topEscuchadas = construirTopEscuchadas(tiempos, tracksPorId, bloqueados, 12);
        long minutosEscuchadosTotales = segundosTotales / 60L;

        Map<String, Integer> afinidadArtista = calcularAfinidadPorArtista(todos, interacciones);
        Map<Categoria, Integer> bonoRecienteCat = calcularBonoRecientePorCategoria(todos, interacciones);
        List<String> artistasFavoritos = extraerArtistasFavoritos(todos, interacciones, tiempos);
        Map<Categoria, Integer> mapaAfinidad = mapaAfinidad(perfil);
        Instant ahora = Instant.now();

        List<TrackEntity> disponibles = new ArrayList<>(todos.stream()
                .filter(t -> !bloqueados.contains(t.getId()))
                .filter(t -> !favoritosIds.contains(t.getId()))
                .filter(t -> filtro == null || t.getCategoria() == filtro)
                .toList());

        // 1. Resolver PRIMERO la canción actual para que toda la cola sea 100% coherente con lo que suena
        TrackEntity actual = resolverTrackPorId(todos, actualId, bloqueados);
        if (actual == null && !disponibles.isEmpty()) {
            List<TrackEntity> preOrden = disponibles.stream()
                    .filter(t -> excluirId == null || !t.getId().equals(excluirId))
                    .sorted(Comparator.comparingInt((TrackEntity t) ->
                            calcularPuntaje(
                                    t,
                                    perfil,
                                    null,
                                    null,
                                    null,
                                    afinidadArtista,
                                    bonoRecienteCat,
                                    segundosPorArtista,
                                    segundosPorCat,
                                    ultimaEscuchaPorTrack,
                                    segundosPorTrack,
                                    vistos,
                                    recienAgregadosIds,
                                    rotarIds,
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
                    extraerFavoritos(todos, favoritosIds, bloqueados),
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

        // Excluimos la canción que ya está sonando de las tarjetas principales para no duplicarla en el Top 12
        String idActualElegido = actual != null ? actual.getId() : null;
        List<TrackEntity> poolRecomendaciones = new ArrayList<>(disponibles.stream()
                .filter(t -> !t.getId().equals(idActualElegido))
                .toList());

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
                    claveArtistaActual,
                    afinidadArtista,
                    bonoRecienteCat,
                    segundosPorArtista,
                    segundosPorCat,
                    ultimaEscuchaPorTrack,
                    segundosPorTrack,
                    vistos,
                    recienAgregadosIds,
                    rotarIds,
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
                estiloActivo,
                claveArtistaActual,
                afinidadArtista,
                segundosPorArtista,
                tieneContextoVivo
        ));

        // Si la canción actual no tiene LIKE ni DISLIKE, la dejamos al final de la cola completa (fuera del Top 12)
        if (actual != null
                && !favoritosIds.contains(actual.getId())
                && !bloqueados.contains(actual.getId())
                && (filtro == null || actual.getCategoria() == filtro)) {
            candidatos.add(actual);
        }

        List<Track> listaEstable = candidatos.stream()
                .map(this::toDto)
                .toList();

        return new EstadoRecomendacion(
                actual != null ? toDto(actual) : null,
                listaEstable,
                extraerFavoritos(todos, favoritosIds, bloqueados),
                mapaAfinidad,
                artistasFavoritos,
                todos.size(),
                true,
                discoveryService.iaActiva(),
                minutosEscuchadosTotales,
                topEscuchadas
        );
    }

    /**
     * Diversifica por artista manteniendo 100% el estilo que está sonando mientras haya canciones disponibles de ese estilo.
     * Elimina el antiguo zig-zag obligatorio de categorías y permite hasta 2 temas del artista en reproducción / favorito.
     */
    private List<TrackEntity> diversificarColaContextual(
            List<TrackEntity> ordenados,
            Categoria estiloActivo,
            String claveArtistaActual,
            Map<String, Integer> afinidadArtista,
            Map<String, Long> segundosPorArtista,
            boolean permitirDosDeArtistaPreferido) {
        if (ordenados.size() <= 2) return ordenados;

        List<TrackEntity> mismoEstilo = new ArrayList<>();
        List<TrackEntity> otrosEstilos = new ArrayList<>();
        for (TrackEntity t : ordenados) {
            if (estiloActivo == null || t.getCategoria() == estiloActivo) {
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
                segundosPorArtista,
                permitirDosDeArtistaPreferido
        );
        ultimoArtista = seleccionarRespetandoCupoTop12(
                otrosEstilos,
                resultado,
                diferidosOtrosEstilos,
                conteoArtistaTop12,
                ultimoArtista,
                claveArtistaActual,
                afinidadArtista,
                segundosPorArtista,
                permitirDosDeArtistaPreferido
        );

        // Fase 2: Agregar el resto del catálogo fuera del Top 12 (o completar si había <12 artistas únicos en total)
        resultado.addAll(diferidosMismoEstilo);
        resultado.addAll(diferidosOtrosEstilos);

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
            Map<String, Long> segundosPorArtista,
            boolean permitirDosDeArtistaPreferido) {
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
                int maxCupo = cupoMaximoArtistaTop12(clave, claveArtistaActual, afinidadArtista, segundosPorArtista, permitirDosDeArtistaPreferido);
                if (conteoArtistaTop12.getOrDefault(clave, 0) < maxCupo && !clave.equals(ultimoArtista)) {
                    elegidoIdx = i;
                    break;
                }
            }
            if (elegidoIdx == -1) {
                for (int i = 0; i < pendientes.size(); i++) {
                    String clave = claveArtistaPrincipal(pendientes.get(i).getArtista());
                    int maxCupo = cupoMaximoArtistaTop12(clave, claveArtistaActual, afinidadArtista, segundosPorArtista, permitirDosDeArtistaPreferido);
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
            Map<String, Long> segundosPorArtista,
            boolean permitirDosDeArtistaPreferido) {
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
            List<TiempoEscuchaEntity> tiempos) {
        Map<String, String> nombreVisiblePorClave = new HashMap<>();
        Map<String, String> clavePorTrack = new HashMap<>();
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
            if (tracksBloqueados.contains(te.getTrackId())) continue;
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
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .map(e -> nombreVisiblePorClave.getOrDefault(e.getKey(), e.getKey()))
                .toList();
    }

    private List<Track> extraerFavoritos(List<TrackEntity> todos, Set<String> favoritosIds, Set<String> bloqueados) {
        Map<String, TrackEntity> porId = new HashMap<>();
        for (TrackEntity t : todos) {
            porId.put(t.getId(), t);
        }
        List<Track> resultado = new ArrayList<>();
        for (String id : favoritosIds) {
            if (bloqueados.contains(id)) continue;
            TrackEntity entity = porId.get(id);
            if (entity != null) {
                resultado.add(toDto(entity));
            }
        }
        return resultado;
    }

    private List<String> extraerTitulosFavoritosRecientes(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            int max) {
        Map<String, TrackEntity> porId = new HashMap<>();
        for (TrackEntity t : todos) {
            porId.put(t.getId(), t);
        }
        List<String> lista = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            if (!vistos.add(inter.getTrackId())) continue;
            TrackEntity track = porId.get(inter.getTrackId());
            if (track == null) continue;
            lista.add(track.getArtista() + " - " + track.getTitulo());
            if (lista.size() >= max) break;
        }
        return lista;
    }

    private List<YouTubeDiscoveryService.ArtistaSemilla> extraerSemillasContextuales(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            List<TiempoEscuchaEntity> tiempos,
            Set<String> bloqueados,
            TrackEntity actualTrack,
            Categoria estiloObjetivo) {
        Map<String, TrackEntity> porId = mapearTracksPorId(todos);

        Map<String, YouTubeDiscoveryService.ArtistaSemilla> semillas = new LinkedHashMap<>();

        // Semilla #1: la canción que está sonando ahora mismo (fidelidad inmediata a lo que escuchás)
        if (actualTrack != null && (estiloObjetivo == null || actualTrack.getCategoria() == estiloObjetivo)) {
            semillas.put(
                    claveArtistaPrincipal(actualTrack.getArtista()),
                    new YouTubeDiscoveryService.ArtistaSemilla(actualTrack.getArtista(), actualTrack.getCategoria())
            );
        }

        // Semillas siguientes: tus Me gusta de ese mismo estilo
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            TrackEntity track = porId.get(inter.getTrackId());
            if (track == null || bloqueados.contains(track.getId())) continue;
            if (estiloObjetivo != null && track.getCategoria() != estiloObjetivo) continue;

            String clave = claveArtistaPrincipal(track.getArtista());
            semillas.putIfAbsent(clave, new YouTubeDiscoveryService.ArtistaSemilla(track.getArtista(), track.getCategoria()));
            if (semillas.size() >= 6) break;
        }

        // Completar hasta 6 semillas con artistas más escuchados (>= 60s) del mismo estilo
        if (semillas.size() < 6) {
            Map<String, Long> segundosPorArtistaEstilo = new HashMap<>();
            Map<String, YouTubeDiscoveryService.ArtistaSemilla> semillaPorArtista = new HashMap<>();
            for (TiempoEscuchaEntity te : tiempos) {
                if (bloqueados.contains(te.getTrackId()) || te.getSegundosEscuchados() <= 0) continue;
                TrackEntity track = porId.get(te.getTrackId());
                if (track == null) continue;
                if (estiloObjetivo != null && track.getCategoria() != estiloObjetivo) continue;
                String clave = claveArtistaPrincipal(track.getArtista());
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
                if (track == null || bloqueados.contains(track.getId())) continue;
                semillas.putIfAbsent(
                        claveArtistaPrincipal(track.getArtista()),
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
            String claveArtistaActual,
            Map<String, Integer> afinidadArtista,
            Map<Categoria, Integer> bonoRecienteCat,
            Map<String, Long> segundosPorArtista,
            Map<Categoria, Long> segundosPorCat,
            Map<String, Instant> ultimaEscuchaPorTrack,
            Map<String, Long> segundosPorTrack,
            Set<String> vistos,
            Set<String> recienAgregadosIds,
            Set<String> rotarIds,
            Instant ahora,
            boolean aplicarVariacionViva) {

        String claveArtista = claveArtistaPrincipal(track.getArtista());
        int bonoEstiloActivo = (estiloActivo != null && track.getCategoria() == estiloActivo) ? 1400 : 0;
        int bonoMismoArtista = (claveArtistaActual != null && claveArtistaActual.equals(claveArtista)) ? 260 : 0;

        // Prioridad fuerte a recomendaciones curadas DIRECTAMENTE para la canción/artista que suena (Gemini IA o Deezer de la misma semilla)
        int bonoContextoCurado = 0;
        String etLower = track.getEtiqueta() == null ? "" : track.getEtiqueta().toLowerCase(Locale.ROOT).trim();
        if (claveArtistaActual != null && !claveArtistaActual.isBlank()) {
            if (etLower.startsWith("gemini ia")) {
                bonoContextoCurado += 420;
            } else if (etLower.startsWith("más de ") || etLower.startsWith("porque escuchás ") || etLower.startsWith("similar a ")) {
                if (etLower.contains(claveArtistaActual)) {
                    bonoContextoCurado += etLower.startsWith("más de ") ? 340 : 310;
                } else {
                    // Evitar que semillas viejas distintas (ej. Miley Cyrus o Feid) tapen la onda de Michael Jackson
                    bonoContextoCurado -= 220;
                }
            }
        } else if (etLower.startsWith("gemini ia")) {
            bonoContextoCurado += 220;
        }

        // Sin el antiguo tope de Math.min(afinidad, 10) para respetar la proporción real de gustos (ej. POP +30 vs PHONK +12)
        int pesoCategoria = perfil.obtenerAfinidad(track.getCategoria()) * 5;
        int pesoReciente = bonoRecienteCat.getOrDefault(track.getCategoria(), 0);
        int pesoArtista = Math.min(afinidadArtista.getOrDefault(claveArtista, 0), 24) * 6;
        int bonoTiempoArtista = (int) Math.min(segundosPorArtista.getOrDefault(claveArtista, 0L) / 60L, 40L) * 6;
        int bonoTiempoCategoria = (int) Math.min(segundosPorCat.getOrDefault(track.getCategoria(), 0L) / 60L, 60L) * 2;
        int penalizacionRecienEscuchada = 0;
        boolean esActual = idActual != null && idActual.equals(track.getId());
        if (!esActual && segundosPorTrack.getOrDefault(track.getId(), 0L) >= 60L) {
            Instant ultima = ultimaEscuchaPorTrack.get(track.getId());
            if (ultima != null && Duration.between(ultima, ahora).toMinutes() < 20) {
                penalizacionRecienEscuchada = -180;
            }
        }
        int bonoFrescura = calcularBonoFrescura(track.getCreadoEn(), ahora);
        int bonoLoteNuevo = recienAgregadosIds.contains(track.getId()) ? 320 : 0;
        int variacionViva = aplicarVariacionViva ? ThreadLocalRandom.current().nextInt(0, 36) : 0;
        int penalizacionRotacion = rotarIds.contains(track.getId()) ? -950 : 0;
        int penalizacionVisto = vistos.contains(track.getId()) ? -5000 : 0;

        return track.getPuntajeBase()
                + bonoEstiloActivo
                + bonoMismoArtista
                + bonoContextoCurado
                + pesoCategoria
                + pesoReciente
                + pesoArtista
                + bonoTiempoArtista
                + bonoTiempoCategoria
                + penalizacionRecienEscuchada
                + bonoFrescura
                + bonoLoteNuevo
                + variacionViva
                + penalizacionRotacion
                + penalizacionVisto;
    }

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
            int limite) {
        return tiempos.stream()
                .filter(te -> te.getSegundosEscuchados() > 0)
                .filter(te -> !bloqueados.contains(te.getTrackId()))
                .filter(te -> tracksPorId.containsKey(te.getTrackId()))
                .sorted(Comparator.comparingLong(TiempoEscuchaEntity::getSegundosEscuchados).reversed())
                .limit(limite)
                .map(te -> toTrackEscuchadaDto(tracksPorId.get(te.getTrackId()), te))
                .toList();
    }

    private List<String> extraerTopCancionesEscuchadasTexto(
            List<TrackEntity> todos,
            List<TiempoEscuchaEntity> tiempos,
            Set<String> bloqueados,
            int limite) {
        Map<String, TrackEntity> porId = mapearTracksPorId(todos);
        return tiempos.stream()
                .filter(te -> te.getSegundosEscuchados() >= 30)
                .filter(te -> !bloqueados.contains(te.getTrackId()))
                .filter(te -> porId.containsKey(te.getTrackId()))
                .sorted(Comparator.comparingLong(TiempoEscuchaEntity::getSegundosEscuchados).reversed())
                .limit(limite)
                .map(te -> {
                    TrackEntity t = porId.get(te.getTrackId());
                    long minutos = Math.max(1L, te.getSegundosEscuchados() / 60L);
                    return t.getArtista() + " - " + t.getTitulo() + " (" + minutos + " min)";
                })
                .toList();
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
        if (et.startsWith("Gemini IA")) {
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
