package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.InteraccionEntity;
import com.fredy.drivemusic.entity.TrackEntity;
import com.fredy.drivemusic.entity.UsuarioPerfilEntity;
import com.fredy.drivemusic.model.AgregarTrackRequest;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.DescubrirResponse;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.Track;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import com.fredy.drivemusic.repository.InteraccionRepository;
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
    private final YouTubeDiscoveryService discoveryService;
    private final JdbcTemplate jdbcTemplate;
    private final RestClient oembedClient;

    public CatalogoService(
            TrackRepository trackRepository,
            UsuarioPerfilRepository perfilRepository,
            InteraccionRepository interaccionRepository,
            YouTubeDiscoveryService discoveryService,
            JdbcTemplate jdbcTemplate) {
        this.trackRepository = trackRepository;
        this.perfilRepository = perfilRepository;
        this.interaccionRepository = interaccionRepository;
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
        try {
            jdbcTemplate.execute("ALTER TABLE perfiles ADD COLUMN IF NOT EXISTS afinidad_urbano integer DEFAULT 0 NOT NULL");
        } catch (Exception ignored) {
            // Ignorar si el motor de BD tiene sintaxis distinta y la columna ya fue creada por JPA
        }
        try {
            jdbcTemplate.execute("ALTER TABLE perfiles ADD COLUMN IF NOT EXISTS afinidad_pop integer DEFAULT 0 NOT NULL");
        } catch (Exception ignored) {
            // Ignorar si el motor de BD tiene sintaxis distinta y la columna ya fue creada por JPA
        }
        try {
            jdbcTemplate.execute("ALTER TABLE tracks DROP CONSTRAINT IF EXISTS tracks_categoria_check");
        } catch (Exception ignored) {
            // Ignorar si el constraint no existe
        }
        try {
            jdbcTemplate.execute("ALTER TABLE interacciones DROP CONSTRAINT IF EXISTS interacciones_tipo_check");
        } catch (Exception ignored) {
            // Ignorar si el constraint no existe
        }
        try {
            jdbcTemplate.execute("UPDATE tracks SET categoria = 'POP' WHERE LOWER(artista) LIKE '%michael jackson%' AND categoria = 'DRIFT_PHONK'");
        } catch (Exception ignored) {
            // Ignorar si la tabla aún no existe
        }
        try {
            jdbcTemplate.execute("DELETE FROM interacciones a USING interacciones b WHERE a.id < b.id AND a.usuario_id = b.usuario_id AND a.track_id = b.track_id AND a.tipo = 'LIKE' AND b.tipo = 'LIKE'");
        } catch (Exception ignored) {
            // Ignorar en motores con sintaxis DELETE distinta (ej. H2 local)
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
                        canal = meta.author_name();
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

        // Si agregás una canción por URL, cuenta como gusto tuyo (una sola vez) y busca similares reales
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
        List<TrackEntity> todos = trackRepository.findAll();
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());

        Set<String> bloqueados = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() == TipoVoto.DISLIKE) {
                bloqueados.add(inter.getTrackId());
            }
        }

        boolean esBusqueda = consulta != null && !consulta.isBlank();
        List<YouTubeDiscoveryService.ArtistaSemilla> semillas = extraerSemillasRecientes(todos, interacciones, filtro);

        int agregados = 0;
        String primerNuevoId = null;
        String fuente;
        List<Track> resultadosBusqueda = new ArrayList<>();
        Set<String> recienAgregadosIds = new HashSet<>();
        Set<String> rotarIds = parsearIdsCsv(rotarIdsCsv);

        if (esBusqueda) {
            String termino = consulta.trim().toLowerCase(Locale.ROOT);
            Set<String> incluidosIds = new HashSet<>();

            if (discoveryService.apiActiva()) {
                var resultado = discoveryService.descubrir(filtro, semillas, consulta);
                fuente = resultado.fuente();
                Set<String> vistosEnLote = new HashSet<>();
                for (TrackEntity candidato : resultado.candidatos()) {
                    if (!vistosEnLote.add(candidato.getYoutubeId())) continue;
                    TrackEntity existente = trackRepository.findByYoutubeId(candidato.getYoutubeId()).orElse(null);
                    if (existente != null) {
                        if (!bloqueados.contains(existente.getId()) && incluidosIds.add(existente.getId())) {
                            resultadosBusqueda.add(toDto(existente));
                            if (primerNuevoId == null) primerNuevoId = existente.getId();
                        }
                    } else {
                        TrackEntity guardado = trackRepository.save(candidato);
                        agregados++;
                        recienAgregadosIds.add(guardado.getId());
                        incluidosIds.add(guardado.getId());
                        resultadosBusqueda.add(toDto(guardado));
                        if (primerNuevoId == null) primerNuevoId = guardado.getId();
                    }
                }
            } else {
                fuente = "Catálogo local";
            }

            // Completar (o cubrir modo sin API key) con coincidencias locales en título, artista o canal
            if (resultadosBusqueda.size() < 12) {
                for (TrackEntity t : todos) {
                    if (bloqueados.contains(t.getId()) || incluidosIds.contains(t.getId())) continue;
                    if (filtro != null && t.getCategoria() != filtro) continue;
                    boolean coincide = t.getTitulo().toLowerCase(Locale.ROOT).contains(termino)
                            || t.getArtista().toLowerCase(Locale.ROOT).contains(termino)
                            || t.getCanal().toLowerCase(Locale.ROOT).contains(termino);
                    if (coincide && incluidosIds.add(t.getId())) {
                        resultadosBusqueda.add(toDto(t));
                        if (primerNuevoId == null) primerNuevoId = t.getId();
                        if (resultadosBusqueda.size() >= 12) break;
                    }
                }
            }
        } else {
            var resultado = discoveryService.descubrir(filtro, semillas, null);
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

        Map<String, Integer> afinidadArtista = calcularAfinidadPorArtista(todos, interacciones);
        Map<Categoria, Integer> bonoRecienteCat = calcularBonoRecientePorCategoria(todos, interacciones);
        List<String> artistasFavoritos = extraerArtistasFavoritos(todos, interacciones);
        Instant ahora = Instant.now();

        List<TrackEntity> baseCandidatos = new ArrayList<>(todos.stream()
                .filter(t -> !bloqueados.contains(t.getId()))
                .filter(t -> !favoritosIds.contains(t.getId()))
                .filter(t -> filtro == null || t.getCategoria() == filtro)
                .toList());

        if (!rotarIds.isEmpty()) {
            java.util.Collections.shuffle(baseCandidatos);
        }

        List<TrackEntity> ordenados = baseCandidatos.stream()
                .sorted(Comparator.comparingInt((TrackEntity t) ->
                        calcularPuntaje(t, perfil, afinidadArtista, bonoRecienteCat, vistos, recienAgregadosIds, rotarIds, ahora)).reversed()
                        .thenComparing((TrackEntity t) -> !rotarIds.isEmpty() ? Instant.EPOCH : t.getCreadoEn(),
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        List<TrackEntity> candidatos = diversificarCola(ordenados);

        Map<Categoria, Integer> mapaAfinidad = mapaAfinidad(perfil);

        TrackEntity actual = null;
        if (actualId != null && !actualId.isBlank() && !bloqueados.contains(actualId)) {
            actual = todos.stream()
                    .filter(t -> t.getId().equals(actualId))
                    .findFirst()
                    .orElse(null);
        }

        if (candidatos.isEmpty()) {
            return new EstadoRecomendacion(
                    actual != null ? toDto(actual) : null,
                    List.of(),
                    extraerFavoritos(todos, favoritosIds, bloqueados),
                    mapaAfinidad,
                    artistasFavoritos,
                    todos.size(),
                    discoveryService.apiActiva()
            );
        }

        if (actual == null && excluirId != null) {
            actual = candidatos.stream()
                    .filter(t -> !t.getId().equals(excluirId))
                    .findFirst()
                    .orElse(candidatos.get(0));
        }

        if (actual == null) {
            actual = candidatos.get(0);
        }

        List<Track> listaEstable = candidatos.stream()
                .map(this::toDto)
                .toList();

        return new EstadoRecomendacion(
                toDto(actual),
                listaEstable,
                extraerFavoritos(todos, favoritosIds, bloqueados),
                mapaAfinidad,
                artistasFavoritos,
                todos.size(),
                discoveryService.apiActiva()
        );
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
            artistaPorTrack.put(t.getId(), t.getArtista());
        }

        Map<String, Integer> mapa = new HashMap<>();
        Set<String> votosUnicos = new HashSet<>();
        for (InteraccionEntity inter : interacciones) {
            String artista = artistaPorTrack.get(inter.getTrackId());
            if (artista == null) continue;
            if (!votosUnicos.add(inter.getTipo() + ":" + inter.getTrackId())) continue;
            if (inter.getTipo() == TipoVoto.LIKE) {
                mapa.merge(artista, 3, Integer::sum);
            } else if (inter.getTipo() == TipoVoto.DISLIKE) {
                mapa.merge(artista, -3, Integer::sum);
            }
        }
        return mapa;
    }

    private List<String> extraerArtistasFavoritos(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones) {
        return calcularAfinidadPorArtista(todos, interacciones).entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .map(Map.Entry::getKey)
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

    private List<YouTubeDiscoveryService.ArtistaSemilla> extraerSemillasRecientes(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones,
            Categoria filtro) {
        Map<String, TrackEntity> porId = new HashMap<>();
        for (TrackEntity t : todos) {
            porId.put(t.getId(), t);
        }

        Map<String, YouTubeDiscoveryService.ArtistaSemilla> semillas = new LinkedHashMap<>();
        for (InteraccionEntity inter : interacciones) {
            if (inter.getTipo() != TipoVoto.LIKE) continue;
            TrackEntity track = porId.get(inter.getTrackId());
            if (track == null) continue;
            if (filtro != null && track.getCategoria() != filtro) continue;

            String clave = claveArtistaPrincipal(track.getArtista());
            semillas.putIfAbsent(clave, new YouTubeDiscoveryService.ArtistaSemilla(track.getArtista(), track.getCategoria()));
            if (semillas.size() >= 6) break;
        }

        if (semillas.isEmpty()) {
            todos.stream()
                    .filter(t -> "USUARIO".equalsIgnoreCase(t.getOrigen()))
                    .filter(t -> filtro == null || t.getCategoria() == filtro)
                    .sorted(Comparator.comparing(TrackEntity::getCreadoEn, Comparator.nullsLast(Comparator.reverseOrder())))
                    .forEach(t -> semillas.putIfAbsent(
                            claveArtistaPrincipal(t.getArtista()),
                            new YouTubeDiscoveryService.ArtistaSemilla(t.getArtista(), t.getCategoria())
                    ));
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

    private List<TrackEntity> diversificarCola(List<TrackEntity> ordenados) {
        if (ordenados.size() <= 2) return ordenados;
        List<TrackEntity> pendientes = new ArrayList<>(ordenados);
        List<TrackEntity> resultado = new ArrayList<>(ordenados.size());
        Set<String> artistasTop12 = new HashSet<>();
        String ultimoArtista = null;
        Categoria ultimaCategoria = null;

        while (!pendientes.isEmpty()) {
            boolean enTop12 = resultado.size() < 12;
            int elegidoIdx = -1;

            if (enTop12) {
                // Priorizamos artista NO repetido en el top 12 y categoría distinta a la anterior
                for (int i = 0; i < pendientes.size(); i++) {
                    TrackEntity t = pendientes.get(i);
                    String clave = claveArtistaPrincipal(t.getArtista());
                    if (!artistasTop12.contains(clave) && t.getCategoria() != ultimaCategoria) {
                        elegidoIdx = i;
                        break;
                    }
                }
                // Si no, artista NO repetido en el top 12 aunque repita categoría
                if (elegidoIdx == -1) {
                    for (int i = 0; i < pendientes.size(); i++) {
                        String clave = claveArtistaPrincipal(pendientes.get(i).getArtista());
                        if (!artistasTop12.contains(clave)) {
                            elegidoIdx = i;
                            break;
                        }
                    }
                }
            }

            if (elegidoIdx == -1) {
                for (int i = 0; i < pendientes.size(); i++) {
                    TrackEntity t = pendientes.get(i);
                    String clave = claveArtistaPrincipal(t.getArtista());
                    if (!clave.equals(ultimoArtista) && t.getCategoria() != ultimaCategoria) {
                        elegidoIdx = i;
                        break;
                    }
                }
            }
            if (elegidoIdx == -1) {
                for (int i = 0; i < pendientes.size(); i++) {
                    String clave = claveArtistaPrincipal(pendientes.get(i).getArtista());
                    if (!clave.equals(ultimoArtista)) {
                        elegidoIdx = i;
                        break;
                    }
                }
            }
            if (elegidoIdx == -1) elegidoIdx = 0;

            TrackEntity elegido = pendientes.remove(elegidoIdx);
            String claveElegido = claveArtistaPrincipal(elegido.getArtista());
            if (enTop12) {
                artistasTop12.add(claveElegido);
            }
            resultado.add(elegido);
            ultimoArtista = claveElegido;
            ultimaCategoria = elegido.getCategoria();
        }
        return resultado;
    }

    static String claveArtistaPrincipal(String artista) {
        if (artista == null || artista.isBlank()) return "varios";
        String norm = artista.toLowerCase(Locale.ROOT).trim();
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
            Map<String, Integer> afinidadArtista,
            Map<Categoria, Integer> bonoRecienteCat,
            Set<String> vistos,
            Set<String> recienAgregadosIds,
            Set<String> rotarIds,
            Instant ahora) {
        int pesoCategoria = Math.min(perfil.obtenerAfinidad(track.getCategoria()), 10) * 5;
        int pesoReciente = bonoRecienteCat.getOrDefault(track.getCategoria(), 0);
        int pesoArtista = Math.min(afinidadArtista.getOrDefault(track.getArtista(), 0), 9) * 8;
        int bonoFrescura = calcularBonoFrescura(track.getCreadoEn(), ahora);
        int bonoLoteNuevo = recienAgregadosIds.contains(track.getId()) ? 140 : 0;
        int penalizacionRotacion = rotarIds.contains(track.getId()) ? -800 : 0;
        int penalizacionVisto = vistos.contains(track.getId()) ? -5000 : 0;
        return track.getPuntajeBase() + pesoCategoria + pesoReciente + pesoArtista
                + bonoFrescura + bonoLoteNuevo + penalizacionRotacion + penalizacionVisto;
    }

    private int calcularBonoFrescura(Instant creadoEn, Instant ahora) {
        if (creadoEn == null) return 0;
        long minutos = Duration.between(creadoEn, ahora).toMinutes();
        if (minutos < 20) return 55;
        if (minutos < 180) return 28;
        if (minutos < 1440) return 12;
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
        if (et.startsWith("Para vos · ")) {
            return "Porque escuchás " + et.substring("Para vos · ".length());
        }
        if (et.startsWith("Similar a ")) {
            return et;
        }
        if (et.startsWith("Nuevo estilo")) {
            return et.replace("Nuevo estilo", "Joyita nueva");
        }
        if (et.startsWith("Basado en ")) {
            return et;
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
