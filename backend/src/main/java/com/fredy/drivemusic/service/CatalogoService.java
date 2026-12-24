package com.fredy.drivemusic.service;

import com.fredy.drivemusic.model.AgregarTrackRequest;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.Track;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CatalogoService {

    private static final Pattern YOUTUBE_ID_PATTERN = Pattern.compile(
            "(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/)|youtu\\.be/)([A-Za-z0-9_-]{11})"
    );
    private static final Pattern RAW_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private final List<Track> catalogo = new CopyOnWriteArrayList<>();
    private final Map<Categoria, Integer> afinidad = new EnumMap<>(Categoria.class);
    private final Set<String> bloqueados = ConcurrentHashMap.newKeySet();
    private final Set<String> reproducidos = ConcurrentHashMap.newKeySet();
    private final RestClient restClient;

    public CatalogoService() {
        this.restClient = RestClient.builder()
                .baseUrl("https://www.youtube.com")
                .build();

        for (Categoria c : Categoria.values()) {
            afinidad.put(c, 0);
        }

        cargarSemilla();
    }

    private void cargarSemilla() {
        catalogo.addAll(List.of(
                new Track("t1", "9j3mEUh7QV4", "Porsche 992 GT3 RS Nightdrive | 4K Cinematic", "LR Media", Categoria.AUTOS, "Night Drive 4K", 10),
                new Track("t2", "4xDzrJKXOOY", "Synthwave Radio - Beats to Chill / Drive", "Lofi Girl", Categoria.MUSICA, "Synthwave", 10),
                new Track("t3", "vv-yqq2pwOo", "Lift Run Shoot - Cameron Hanes x David Goggins", "Elevation 0m", Categoria.AUTOSUPERACION, "Disciplina", 10),
                new Track("t4", "LuDN2bCIyus", "Ken Block's Gymkhana Five: San Francisco", "DC Shoes", Categoria.AUTOS, "Drift / Motor", 9),
                new Track("t5", "K4DyBUG242c", "Cartoon, Jéja - On & On (feat. Daniel Levi)", "NoCopyrightSounds", Categoria.MUSICA, "Electrónica", 9),
                new Track("t6", "H14bBuluwB8", "Grit: The Power of Passion and Perseverance", "TED - Angela Duckworth", Categoria.AUTOSUPERACION, "Mentalidad", 9),
                new Track("t7", "SO2Li9BMQp8", "Ken Block's Electrikhana: Las Vegas", "Hoonigan", Categoria.AUTOS, "Audi S1 Hoonitron", 8),
                new Track("t8", "J2X5mJ3HDYE", "DEAF KEV - Invincible", "NoCopyrightSounds", Categoria.MUSICA, "Glitch Hop", 8)
        ));
    }

    public List<Track> listar(Categoria filtro) {
        return catalogo.stream()
                .filter(t -> !bloqueados.contains(t.id()))
                .filter(t -> filtro == null || t.categoria() == filtro)
                .toList();
    }

    public synchronized EstadoRecomendacion obtenerEstado(Categoria filtro, String actualId) {
        List<Track> candidatos = catalogo.stream()
                .filter(t -> !bloqueados.contains(t.id()))
                .filter(t -> filtro == null || t.categoria() == filtro)
                .sorted(Comparator.comparingInt(this::calcularPuntaje).reversed())
                .toList();

        if (candidatos.isEmpty()) {
            return new EstadoRecomendacion(null, List.of(), Map.copyOf(afinidad));
        }

        Track actual = null;
        if (actualId != null && !actualId.isBlank()) {
            actual = candidatos.stream()
                    .filter(t -> t.id().equals(actualId))
                    .findFirst()
                    .orElse(null);
        }

        if (actual == null) {
            actual = candidatos.get(0);
        }

        String elegidoId = actual.id();
        List<Track> cola = candidatos.stream()
                .filter(t -> !t.id().equals(elegidoId))
                .toList();

        return new EstadoRecomendacion(actual, cola, Map.copyOf(afinidad));
    }

    public synchronized EstadoRecomendacion registrarVoto(String trackId, TipoVoto tipo, Categoria filtro) {
        Track track = catalogo.stream()
                .filter(t -> t.id().equals(trackId))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No existe el track " + trackId));

        reproducidos.add(track.id());

        switch (tipo) {
            case LIKE -> afinidad.merge(track.categoria(), 2, Integer::sum);
            case DISLIKE -> {
                afinidad.merge(track.categoria(), -2, (actual, delta) -> Math.max(-5, actual + delta));
                bloqueados.add(track.id());
            }
            case SKIP -> {
                // Solo avanza al siguiente sin castigar la categoría
            }
        }

        List<Track> disponibles = new ArrayList<>(catalogo.stream()
                .filter(t -> !bloqueados.contains(t.id()))
                .filter(t -> filtro == null || t.categoria() == filtro)
                .filter(t -> !t.id().equals(trackId))
                .sorted(Comparator.comparingInt(this::calcularPuntaje).reversed())
                .toList());

        // Si ya vio todos, reinicia la marca de reproducidos para seguir rotando
        if (disponibles.isEmpty() && !bloqueados.contains(trackId)) {
            reproducidos.clear();
            return obtenerEstado(filtro, null);
        }

        if (disponibles.isEmpty()) {
            return new EstadoRecomendacion(null, List.of(), Map.copyOf(afinidad));
        }

        Track siguiente = disponibles.get(0);
        List<Track> cola = disponibles.subList(1, disponibles.size());
        return new EstadoRecomendacion(siguiente, List.copyOf(cola), Map.copyOf(afinidad));
    }

    public synchronized Track agregarDesdeUrl(AgregarTrackRequest request) {
        String youtubeId = extraerYoutubeId(request.urlYoutube().trim());

        String titulo = "Video de YouTube (" + youtubeId + ")";
        String canal = "YouTube";

        try {
            OEmbedResponse meta = restClient.get()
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
            // Si oEmbed falla o el video no es público, conservamos un título base
        }

        String etiqueta = (request.etiqueta() == null || request.etiqueta().isBlank())
                ? "Agregado por vos"
                : request.etiqueta().trim();

        Track nuevo = new Track(
                "u-" + UUID.randomUUID().toString().substring(0, 8),
                youtubeId,
                titulo,
                canal,
                request.categoria(),
                etiqueta,
                15
        );
        catalogo.add(0, nuevo);
        return nuevo;
    }

    private int calcularPuntaje(Track track) {
        int pesoCategoria = afinidad.getOrDefault(track.categoria(), 0) * 10;
        int penalizacionVisto = reproducidos.contains(track.id()) ? -50 : 0;
        return track.puntajeBase() + pesoCategoria + penalizacionVisto;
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
