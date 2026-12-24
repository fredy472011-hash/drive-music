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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.Comparator;
import java.util.EnumMap;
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
    private final RestClient oembedClient;

    public CatalogoService(
            TrackRepository trackRepository,
            UsuarioPerfilRepository perfilRepository,
            InteraccionRepository interaccionRepository,
            YouTubeDiscoveryService discoveryService) {
        this.trackRepository = trackRepository;
        this.perfilRepository = perfilRepository;
        this.interaccionRepository = interaccionRepository;
        this.discoveryService = discoveryService;
        this.oembedClient = RestClient.builder().baseUrl("https://www.youtube.com").build();
    }

    @PostConstruct
    @Transactional
    public void inicializarSemilla() {
        if (trackRepository.count() == 0) {
            trackRepository.saveAll(List.of(
                    new TrackEntity("t1", "9j3mEUh7QV4", "Porsche 992 GT3 RS Nightdrive | 4K Cinematic", "LR Media", Categoria.AUTOS, "Night Drive 4K", 10, "SEMILLA"),
                    new TrackEntity("t2", "4xDzrJKXOOY", "Synthwave Radio - Beats to Chill / Drive", "Lofi Girl", Categoria.MUSICA, "Synthwave", 10, "SEMILLA"),
                    new TrackEntity("t3", "vv-yqq2pwOo", "Lift Run Shoot - Cameron Hanes x David Goggins", "Elevation 0m", Categoria.AUTOSUPERACION, "Disciplina", 10, "SEMILLA"),
                    new TrackEntity("t4", "LuDN2bCIyus", "Ken Block's Gymkhana Five: San Francisco", "DC Shoes", Categoria.AUTOS, "Drift / Motor", 9, "SEMILLA"),
                    new TrackEntity("t5", "K4DyBUG242c", "Cartoon, Jéja - On & On (feat. Daniel Levi)", "NoCopyrightSounds", Categoria.MUSICA, "Electrónica", 9, "SEMILLA"),
                    new TrackEntity("t6", "H14bBuluwB8", "Grit: The Power of Passion and Perseverance", "TED - Angela Duckworth", Categoria.AUTOSUPERACION, "Mentalidad", 9, "SEMILLA"),
                    new TrackEntity("t7", "SO2Li9BMQp8", "Ken Block's Electrikhana: Las Vegas", "Hoonigan", Categoria.AUTOS, "Audi S1 Hoonitron", 8, "SEMILLA"),
                    new TrackEntity("t8", "J2X5mJ3HDYE", "DEAF KEV - Invincible", "NoCopyrightSounds", Categoria.MUSICA, "Glitch Hop", 8, "SEMILLA")
            ));
        }

        if (!perfilRepository.existsById(USUARIO_LOCAL_ID)) {
            perfilRepository.save(new UsuarioPerfilEntity(USUARIO_LOCAL_ID, "Fredy (Local)", "", ""));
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
    public EstadoRecomendacion registrarVoto(String usuarioId, String trackId, TipoVoto tipo, Categoria filtro) {
        TrackEntity track = trackRepository.findById(trackId)
                .orElseThrow(() -> new NoSuchElementException("No existe el track " + trackId));

        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");
        interaccionRepository.save(new InteraccionEntity(perfil.getId(), track.getId(), tipo));

        switch (tipo) {
            case LIKE -> perfil.ajustarAfinidad(track.getCategoria(), 2);
            case DISLIKE -> perfil.ajustarAfinidad(track.getCategoria(), -2);
            case SKIP -> {
                // Solo avanza al siguiente
            }
        }
        perfilRepository.save(perfil);

        return construirEstado(perfil, filtro, null, trackId);
    }

    @Transactional
    public Track agregarDesdeUrl(AgregarTrackRequest request) {
        String youtubeId = extraerYoutubeId(request.urlYoutube().trim());

        var existente = trackRepository.findByYoutubeId(youtubeId);
        if (existente.isPresent()) {
            return toDto(existente.get());
        }

        String titulo = "Video de YouTube (" + youtubeId + ")";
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
            // Conservamos el título por defecto si oEmbed no responde
        }

        String etiqueta = (request.etiqueta() == null || request.etiqueta().isBlank())
                ? "Agregado por vos"
                : request.etiqueta().trim();

        TrackEntity entidad = new TrackEntity(
                "u-" + UUID.randomUUID().toString().substring(0, 8),
                youtubeId,
                titulo,
                canal,
                request.categoria(),
                etiqueta,
                15,
                "USUARIO"
        );
        return toDto(trackRepository.save(entidad));
    }

    @Transactional
    public DescubrirResponse descubrirNuevos(String usuarioId, Categoria filtro, String consulta) {
        UsuarioPerfilEntity perfil = obtenerOCrearPerfil(usuarioId, "Fredy (Local)", "", "");

        Categoria categoriaObjetivo = filtro != null ? filtro : categoriaFavorita(perfil);
        var resultado = discoveryService.descubrir(categoriaObjetivo, consulta);

        int agregados = 0;
        String primerNuevoId = null;
        for (TrackEntity candidato : resultado.candidatos()) {
            if (!trackRepository.existsByYoutubeId(candidato.getYoutubeId())) {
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

        List<TrackEntity> candidatos = todos.stream()
                .filter(t -> !bloqueados.contains(t.getId()))
                .filter(t -> filtro == null || t.getCategoria() == filtro)
                .sorted(Comparator.comparingInt((TrackEntity t) -> calcularPuntaje(t, perfil, vistos)).reversed())
                .toList();

        Map<Categoria, Integer> mapaAfinidad = mapaAfinidad(perfil);

        if (candidatos.isEmpty()) {
            return new EstadoRecomendacion(
                    null,
                    List.of(),
                    extraerFavoritos(todos, favoritosIds, bloqueados),
                    mapaAfinidad,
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
        List<Track> cola = candidatos.stream()
                .filter(t -> !t.getId().equals(elegidoId))
                .map(this::toDto)
                .toList();

        return new EstadoRecomendacion(
                toDto(actual),
                cola,
                extraerFavoritos(todos, favoritosIds, bloqueados),
                mapaAfinidad,
                todos.size(),
                discoveryService.apiActiva()
        );
    }

    private List<Track> extraerFavoritos(List<TrackEntity> todos, Set<String> favoritosIds, Set<String> bloqueados) {
        return todos.stream()
                .filter(t -> favoritosIds.contains(t.getId()) && !bloqueados.contains(t.getId()))
                .map(this::toDto)
                .toList();
    }

    private int calcularPuntaje(TrackEntity track, UsuarioPerfilEntity perfil, Set<String> vistos) {
        int pesoCategoria = perfil.obtenerAfinidad(track.getCategoria()) * 10;
        int penalizacionVisto = vistos.contains(track.getId()) ? -50 : 0;
        return track.getPuntajeBase() + pesoCategoria + penalizacionVisto;
    }

    private Categoria categoriaFavorita(UsuarioPerfilEntity perfil) {
        Categoria mejor = Categoria.MUSICA;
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
        map.put(Categoria.AUTOS, perfil.getAfinidadAutos());
        map.put(Categoria.MUSICA, perfil.getAfinidadMusica());
        map.put(Categoria.AUTOSUPERACION, perfil.getAfinidadAutosuperacion());
        return Map.copyOf(map);
    }

    private Track toDto(TrackEntity entity) {
        return new Track(
                entity.getId(),
                entity.getYoutubeId(),
                entity.getTitulo(),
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
