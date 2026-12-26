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

import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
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
            jdbcTemplate.execute("ALTER TABLE tracks DROP CONSTRAINT IF EXISTS tracks_categoria_check");
        } catch (Exception ignored) {
            // Ignorar si el constraint no existe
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
        interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), tipo));

        switch (tipo) {
            case LIKE -> perfil.ajustarAfinidad(track.getCategoria(), 2);
            case DISLIKE -> perfil.ajustarAfinidad(track.getCategoria(), -2);
            case SKIP -> {
                // Avanza al siguiente sin castigar la categoría
            }
        }
        perfilRepository.save(perfil);

        String sonandoId = (actualId != null && !actualId.isBlank()) ? actualId : trackId;
        if (tipo == TipoVoto.LIKE) {
            return construirEstado(perfil, filtro, sonandoId, null);
        }
        if (tipo == TipoVoto.DISLIKE && !sonandoId.equals(trackId)) {
            return construirEstado(perfil, filtro, sonandoId, null);
        }
        return construirEstado(perfil, filtro, null, trackId);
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
            String etiqueta = (request.etiqueta() == null || request.etiqueta().isBlank())
                    ? "Tu música"
                    : request.etiqueta().trim();

            guardada = trackRepository.save(new TrackEntity(
                    "u-" + UUID.randomUUID().toString().substring(0, 8),
                    youtubeId,
                    titulo,
                    artista,
                    canal,
                    request.categoria(),
                    etiqueta,
                    16,
                    "USUARIO"
            ));
        }

        // Si agregás una canción por URL, cuenta como gusto tuyo y busca similares reales
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        interaccionRepository.save(new InteraccionEntity(perfil.getId(), guardada.getId(), TipoVoto.LIKE));
        perfil.ajustarAfinidad(guardada.getCategoria(), 2);
        perfilRepository.save(perfil);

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
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        List<TrackEntity> todos = trackRepository.findAll();
        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());

        List<String> artistasFav = extraerArtistasFavoritos(todos, interacciones);
        Categoria categoriaObjetivo = filtro != null ? filtro : categoriaFavorita(perfil);

        var resultado = discoveryService.descubrir(categoriaObjetivo, artistasFav, consulta);

        int agregados = 0;
        String primerNuevoId = null;
        Set<String> vistosEnLote = new HashSet<>();
        for (TrackEntity candidato : resultado.candidatos()) {
            if (vistosEnLote.add(candidato.getYoutubeId())
                    && !trackRepository.existsByYoutubeId(candidato.getYoutubeId())) {
                TrackEntity guardado = trackRepository.save(candidato);
                if (primerNuevoId == null) {
                    primerNuevoId = guardado.getId();
                }
                agregados++;
            }
        }

        EstadoRecomendacion estado = construirEstado(perfil, filtro, primerNuevoId, null);
        return new DescubrirResponse(agregados, resultado.fuente(), estado);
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

        List<InteraccionEntity> interacciones = interaccionRepository.findByUsuarioIdOrderByCreadoEnDesc(perfil.getId());
        Set<String> bloqueados = new HashSet<>();
        Set<String> vistos = new HashSet<>();
        Set<String> favoritosIds = new LinkedHashSet<>();

        for (InteraccionEntity inter : interacciones) {
            switch (inter.getTipo()) {
                case DISLIKE -> bloqueados.add(inter.getTrackId());
                case LIKE -> {
                    favoritosIds.add(inter.getTrackId());
                    vistos.add(inter.getTrackId());
                }
                case SKIP -> vistos.add(inter.getTrackId());
            }
        }

        List<TrackEntity> todos = trackRepository.findAll();
        Map<String, Integer> afinidadArtista = calcularAfinidadPorArtista(todos, interacciones);
        List<String> artistasFavoritos = extraerArtistasFavoritos(todos, interacciones);

        List<TrackEntity> ordenados = todos.stream()
                .filter(t -> !bloqueados.contains(t.getId()))
                .filter(t -> filtro == null || t.getCategoria() == filtro)
                .sorted(Comparator.comparingInt((TrackEntity t) ->
                        calcularPuntaje(t, perfil, afinidadArtista, vistos)).reversed())
                .toList();

        List<TrackEntity> candidatos = diversificarCola(ordenados);

        Map<Categoria, Integer> mapaAfinidad = mapaAfinidad(perfil);

        if (candidatos.isEmpty()) {
            return new EstadoRecomendacion(
                    null,
                    List.of(),
                    extraerFavoritos(todos, favoritosIds, bloqueados),
                    mapaAfinidad,
                    artistasFavoritos,
                    todos.size(),
                    discoveryService.apiActiva()
            );
        }

        TrackEntity actual = null;
        if (actualId != null && !actualId.isBlank()) {
            actual = candidatos.stream()
                    .filter(t -> t.getId().equals(actualId))
                    .findFirst()
                    .orElse(null);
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

        String elegidoId = actual.getId();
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

    private Map<String, Integer> calcularAfinidadPorArtista(
            List<TrackEntity> todos,
            List<InteraccionEntity> interacciones) {
        Map<String, String> artistaPorTrack = new HashMap<>();
        for (TrackEntity t : todos) {
            artistaPorTrack.put(t.getId(), t.getArtista());
        }

        Map<String, Integer> mapa = new HashMap<>();
        for (InteraccionEntity inter : interacciones) {
            String artista = artistaPorTrack.get(inter.getTrackId());
            if (artista == null) continue;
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
        return todos.stream()
                .filter(t -> favoritosIds.contains(t.getId()) && !bloqueados.contains(t.getId()))
                .map(this::toDto)
                .toList();
    }

    private List<TrackEntity> diversificarCola(List<TrackEntity> ordenados) {
        if (ordenados.size() <= 2) return ordenados;
        List<TrackEntity> pendientes = new java.util.ArrayList<>(ordenados);
        List<TrackEntity> resultado = new java.util.ArrayList<>(ordenados.size());
        String ultimoArtista = null;
        Categoria ultimaCategoria = null;

        while (!pendientes.isEmpty()) {
            int elegidoIdx = -1;
            // Priorizamos cambiar tanto de artista como de subgénero cuando sea posible
            for (int i = 0; i < pendientes.size(); i++) {
                TrackEntity t = pendientes.get(i);
                if (!t.getArtista().equalsIgnoreCase(ultimoArtista) && t.getCategoria() != ultimaCategoria) {
                    elegidoIdx = i;
                    break;
                }
            }
            // Si no, al menos cambiar de artista
            if (elegidoIdx == -1) {
                for (int i = 0; i < pendientes.size(); i++) {
                    if (!pendientes.get(i).getArtista().equalsIgnoreCase(ultimoArtista)) {
                        elegidoIdx = i;
                        break;
                    }
                }
            }
            if (elegidoIdx == -1) elegidoIdx = 0;

            TrackEntity elegido = pendientes.remove(elegidoIdx);
            resultado.add(elegido);
            ultimoArtista = elegido.getArtista();
            ultimaCategoria = elegido.getCategoria();
        }
        return resultado;
    }

    private int calcularPuntaje(
            TrackEntity track,
            UsuarioPerfilEntity perfil,
            Map<String, Integer> afinidadArtista,
            Set<String> vistos) {
        int pesoCategoria = perfil.obtenerAfinidad(track.getCategoria()) * 10;
        int pesoArtista = afinidadArtista.getOrDefault(track.getArtista(), 0) * 15;
        int penalizacionVisto = vistos.contains(track.getId()) ? -5000 : 0;
        return track.getPuntajeBase() + pesoCategoria + pesoArtista + penalizacionVisto;
    }

    private Categoria categoriaFavorita(UsuarioPerfilEntity perfil) {
        Categoria mejor = Categoria.DRIFT_PHONK;
        int max = Integer.MIN_VALUE;
        for (Categoria c : Categoria.values()) {
            int val = perfil.obtenerAfinidad(c);
            if (val > max) {
                max = val;
                mejor = c;
            }
        }
        return max == 0 ? null : mejor;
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
                entity.getEtiqueta(),
                entity.getPuntajeBase()
        );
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
