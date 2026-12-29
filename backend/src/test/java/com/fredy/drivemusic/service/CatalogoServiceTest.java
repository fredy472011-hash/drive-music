package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.TrackEntity;
import com.fredy.drivemusic.entity.UsuarioEntity;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.RegistroRequest;
import com.fredy.drivemusic.model.TrackEscuchadaDto;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import com.fredy.drivemusic.repository.TrackRepository;
import com.fredy.drivemusic.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:drivemusic_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CatalogoServiceTest {

    @Autowired
    private CatalogoService service;

    @Autowired
    private TrackRepository trackRepository;

    @Autowired
    private YouTubeDiscoveryService discoveryService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Test
    void likeSubeAfinidadDeSubgeneroYMantieneCancionActual() {
        EstadoRecomendacion inicial = service.obtenerEstado("test-user", null, null);
        assertNotNull(inicial.actual());

        String idActual = inicial.actual().id();
        String artista = inicial.actual().artista();
        Categoria catActual = inicial.actual().categoria();

        EstadoRecomendacion trasLike = service.registrarVoto("test-user", idActual, TipoVoto.LIKE, null, idActual);

        assertEquals(2, trasLike.afinidad().get(catActual));
        assertTrue(trasLike.artistasFavoritos().contains(artista));
        assertFalse(trasLike.favoritos().isEmpty());
        assertEquals(idActual, trasLike.actual().id());

        EstadoRecomendacion trasSkip = service.registrarVoto("test-user", idActual, TipoVoto.SKIP, null, idActual);
        assertNotEquals(idActual, trasSkip.actual().id());
    }

    @Test
    void dislikeExcluyeElVideoParaEseUsuario() {
        String id = service.listar("test-user", null).get(0).id();

        service.registrarVoto("test-user", id, TipoVoto.DISLIKE, null, id);

        boolean sigueEnCatalogo = service.listar("test-user", null).stream().anyMatch(t -> t.id().equals(id));
        assertFalse(sigueEnCatalogo);
    }

    @Test
    void extraeYoutubeIdDeDistintosFormatos() {
        assertEquals("Rj4RfirEoQQ", CatalogoService.extraerYoutubeId("https://www.youtube.com/watch?v=Rj4RfirEoQQ"));
        assertEquals("ao4RCon11eY", CatalogoService.extraerYoutubeId("https://youtu.be/ao4RCon11eY?si=abc"));
        assertEquals("317RHaFF7Xk", CatalogoService.extraerYoutubeId("317RHaFF7Xk"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoService.extraerYoutubeId("https://google.com"));
    }

    @Test
    void permiteGuardarYVotarCategoriaMixUrbano() {
        TrackEntity track = trackRepository.save(new TrackEntity(
                "urb-test-1",
                "dQw4w9WgXcQ",
                "Track Urbano Test",
                "Akon",
                "AkonVEVO",
                Categoria.MIX_URBANO,
                "Test Urbano",
                10,
                "USUARIO"
        ));

        EstadoRecomendacion trasLike = service.registrarVoto(
                "test-user",
                track.getId(),
                TipoVoto.LIKE,
                null,
                track.getId()
        );

        assertEquals(2, trasLike.afinidad().get(Categoria.MIX_URBANO));
    }

    @Test
    void permiteCategoriaPop() {
        TrackEntity track = trackRepository.save(new TrackEntity(
                "pop-test-1",
                "34Na4j8AVgA",
                "The Weeknd - Starboy",
                "The Weeknd",
                "TheWeekndVEVO",
                Categoria.POP,
                "Pop Test",
                14,
                "USUARIO"
        ));

        EstadoRecomendacion trasLike = service.registrarVoto(
                "test-user",
                track.getId(),
                TipoVoto.LIKE,
                null,
                track.getId()
        );

        assertEquals(2, trasLike.afinidad().get(Categoria.POP));
    }

    @Test
    void descubrirMantieneCancionActualSiEstaSonando() {
        EstadoRecomendacion inicial = service.obtenerEstado("test-user", null, null);
        String idActual = inicial.actual().id();

        var resp = service.descubrirNuevos("test-user", null, null, idActual);

        assertNotNull(resp.estado().actual());
        assertEquals(idActual, resp.estado().actual().id());
    }

    @Test
    void colaNoRepiteMismoArtistaEnPrimerasDoceTarjetas() {
        trackRepository.save(new TrackEntity("s1", "aa111111111", "SHADXWBXRN - DYNAMIC", "SHADXWBXRN", "C", Categoria.DRIFT_PHONK, "P", 20, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("s2", "aa222222222", "SHADXWBXRN - KNIGHT", "SHADXWBXRN", "C", Categoria.DRIFT_PHONK, "P", 20, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("s3", "aa333333333", "SHADXWBXRN - BLAST", "SHADXWBXRN", "C", Categoria.DRIFT_PHONK, "P", 20, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("k1", "bb111111111", "KUTE - CAOS", "KUTE", "C", Categoria.SYNTH_PHONK, "P", 19, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("k2", "bb222222222", "KUTE, zxcursed - SHINIGAMI", "KUTE, zxcursed", "C", Categoria.SYNTH_PHONK, "P", 19, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("k3", "bb333333333", "KUTE x RAIZHELL - ANUBIS", "KUTE x RAIZHELL", "C", Categoria.SYNTH_PHONK, "P", 19, "YOUTUBE_API"));

        EstadoRecomendacion estado = service.obtenerEstado("test-user", null, null);
        long shadxEnTop12 = estado.cola().stream()
                .limit(12)
                .filter(t -> CatalogoService.claveArtistaPrincipal(t.artista()).equals("shadxwbxrn"))
                .count();
        long kuteEnTop12 = estado.cola().stream()
                .limit(12)
                .filter(t -> CatalogoService.claveArtistaPrincipal(t.artista()).equals("kute"))
                .count();

        assertEquals(1, shadxEnTop12);
        assertEquals(1, kuteEnTop12);
    }

    @Test
    void toggleLikePermiteDarYQuitarMeGusta() {
        EstadoRecomendacion inicial = service.obtenerEstado("test-user", null, null);
        String idActual = inicial.actual().id();
        Categoria catActual = inicial.actual().categoria();

        EstadoRecomendacion conLike = service.registrarVoto("test-user", idActual, TipoVoto.LIKE, null, idActual);
        assertTrue(conLike.favoritos().stream().anyMatch(t -> t.id().equals(idActual)));
        assertFalse(conLike.cola().stream().anyMatch(t -> t.id().equals(idActual)));
        assertEquals(2, conLike.afinidad().get(catActual));
        assertEquals(idActual, conLike.actual().id());

        // Un segundo LIKE repetido no debe volver a sumar puntos al estilo
        EstadoRecomendacion likeRepetido = service.registrarVoto("test-user", idActual, TipoVoto.LIKE, null, idActual);
        assertEquals(2, likeRepetido.afinidad().get(catActual));

        EstadoRecomendacion sinLike = service.registrarVoto("test-user", idActual, TipoVoto.UNLIKE, null, idActual);
        assertFalse(sinLike.favoritos().stream().anyMatch(t -> t.id().equals(idActual)));
        assertTrue(sinLike.cola().stream().anyMatch(t -> t.id().equals(idActual)));
        assertEquals(0, sinLike.afinidad().get(catActual));
        assertEquals(idActual, sinLike.actual().id());
    }

    @Test
    void descubrirRotaLasTarjetasVisiblesParaMostrarNuevas() {
        EstadoRecomendacion inicial = service.obtenerEstado("test-user", null, null);
        String idActual = inicial.actual().id();
        String primerasTres = inicial.cola().stream()
                .limit(3)
                .map(t -> t.id())
                .reduce((a, b) -> a + "," + b)
                .orElse("");
        String primeraAntes = inicial.cola().get(0).id();

        var resp = service.descubrirNuevos("test-user", null, null, idActual, primerasTres);

        assertEquals(idActual, resp.estado().actual().id());
        assertNotEquals(primeraAntes, resp.estado().cola().get(0).id());
    }

    @Test
    void busquedaDevuelveTodasLasCancionesDelArtistaBuscado() {
        trackRepository.save(new TrackEntity("mj1", "mj111111111", "Michael Jackson - Billie Jean", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("mj2", "mj222222222", "Michael Jackson - Beat It", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("mj3", "mj333333333", "Michael Jackson - Thriller", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("mj4", "mj444444444", "Michael Jackson - Smooth Criminal", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));

        EstadoRecomendacion inicial = service.obtenerEstado("test-user", null, null);
        String idActual = inicial.actual().id();

        var resp = service.descubrirNuevos("test-user", null, "Michael Jackson", idActual);

        assertTrue(resp.resultadosBusqueda().size() >= 4);
        assertTrue(resp.resultadosBusqueda().stream()
                .allMatch(t -> t.artista().toLowerCase().contains("michael jackson")
                        || t.titulo().toLowerCase().contains("michael jackson")));
        assertEquals(idActual, resp.estado().actual().id());
    }

    @Test
    void ronda1_mantieneCienPorCientoEstiloActualEIncluyeOtroTemaDelMismoArtista() {
        trackRepository.save(new TrackEntity("mj-play", "mj000000001", "Michael Jackson - Rock With You", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("mj-hit1", "mj000000002", "Michael Jackson - Billie Jean", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("mj-hit2", "mj000000003", "Michael Jackson - Beat It", "Michael Jackson", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        for (int i = 1; i <= 12; i++) {
            trackRepository.save(new TrackEntity(
                    "pop-" + i,
                    String.format("pp%09d", i),
                    "Artista Pop " + i + " - Hit " + i,
                    "Artista Pop " + i,
                    "PopChannel",
                    Categoria.POP,
                    "Pop",
                    14,
                    "YOUTUBE_API"
            ));
        }
        for (int i = 1; i <= 10; i++) {
            trackRepository.save(new TrackEntity(
                    "phonk-" + i,
                    String.format("pk%09d", i),
                    "Phonk Artist " + i + " - Drift " + i,
                    "Phonk Artist " + i,
                    "PhonkChannel",
                    Categoria.DRIFT_PHONK,
                    "Phonk",
                    14,
                    "YOUTUBE_API"
            ));
        }

        // Simulamos afinidad POP alta y canción actual de Michael Jackson (POP)
        service.registrarVoto("fredy", "pop-1", TipoVoto.LIKE, null, "mj-play");
        service.registrarVoto("fredy", "pop-2", TipoVoto.LIKE, null, "mj-play");
        EstadoRecomendacion estado = service.obtenerEstado("fredy", null, "mj-play");

        var top12 = estado.cola().stream()
                .filter(t -> !t.id().equals("mj-play"))
                .limit(12)
                .toList();

        assertEquals(12, top12.size());
        // 100% de las 12 tarjetas deben ser del estilo que está sonando (POP)
        assertTrue(top12.stream().allMatch(t -> t.categoria() == Categoria.POP));
        // Debe recomendar otros hits de Michael Jackson sin repetir Rock With You
        assertTrue(top12.stream().anyMatch(t -> t.artista().equals("Michael Jackson")));
        assertFalse(top12.stream().anyMatch(t -> t.id().equals("mj-play")));
    }

    @Test
    void ronda2_busquedaSinTildesYParserInnerTubeFiltraShortsMixesYNavidad() {
        trackRepository.save(new TrackEntity("bb-1", "Cr8K88UcO0s", "Bad Bunny - Tití Me Preguntó (Video Oficial)", "Bad Bunny", "Bad Bunny", Categoria.MIX_URBANO, "Urbano", 15, "YOUTUBE_API"));

        assertTrue(YouTubeDiscoveryService.coincideConBusqueda(
                "Bad Bunny - Tití Me Preguntó (Video Oficial)",
                "Bad Bunny",
                "Bad Bunny",
                "titi me pregunto"
        ));
        assertFalse(YouTubeDiscoveryService.coincideConBusqueda(
                "You better start studying now",
                "Lofi Girl",
                "Lofi Girl",
                "bad bunny"
        ));

        String sampleInnerTubeJson = """
                {"contents":[
                  {"videoRenderer":{"videoId":"Cr8K88UcO0s","title":{"runs":[{"text":"Bad Bunny - Tit\\u00ed Me Pregunt\\u00f3 (Video Oficial)"}]},"ownerText":{"runs":[{"text":"Bad Bunny"}]},"lengthText":{"accessibility":{"accessibilityData":{"label":"4 minutos y 3 segundos"}},"simpleText":"4:03"}}},
                  {"videoRenderer":{"videoId":"short111111","title":{"runs":[{"text":"Bad Bunny #shorts clip"}]},"ownerText":{"runs":[{"text":"Shorts"}]},"lengthText":{"accessibility":{"accessibilityData":{"label":"29 segundos"}},"simpleText":"0:29"}}},
                  {"videoRenderer":{"videoId":"xmas1111111","title":{"runs":[{"text":"Christina Aguilera - This Christmas"}]},"ownerText":{"runs":[{"text":"CA"}]},"lengthText":{"accessibility":{"accessibilityData":{"label":"3 minutos"}},"simpleText":"3:30"}}},
                  {"videoRenderer":{"videoId":"mix1hour111","title":{"runs":[{"text":"Bad Bunny Mix 2026"}]},"ownerText":{"runs":[{"text":"Mix"}]},"lengthText":{"accessibility":{"accessibilityData":{"label":"1 hora"}},"simpleText":"1:15:00"}}}
                ]}
                """;
        var parseados = YouTubeDiscoveryService.parsearRespuestaInnerTube(
                sampleInnerTubeJson,
                Categoria.MIX_URBANO,
                10,
                "Búsqueda",
                null,
                false
        );
        assertEquals(1, parseados.size());
        assertEquals("Cr8K88UcO0s", parseados.get(0).getYoutubeId());
        assertTrue(parseados.get(0).getTitulo().contains("Tití Me Preguntó"));

        var sugerenciasIa = GeminiCuratorService.parsearSugerenciasJson("""
                [{"artista":"Michael Jackson","cancion":"Human Nature","motivo":"Pop ochentoso suave"},
                 {"motivo":"Funk 80s","cancion":"1999","artista":"Prince"}]
                """);
        assertEquals(2, sugerenciasIa.size());
        assertEquals("Michael Jackson", sugerenciasIa.get(0).artista());
        assertEquals("Prince", sugerenciasIa.get(1).artista());
        assertEquals("1999", sugerenciasIa.get(1).cancion());
    }

    @Test
    void ronda3_cambiarDeCancionPivotaCienPorCientoAlNuevoEstilo() {
        for (int i = 1; i <= 16; i++) {
            trackRepository.save(new TrackEntity("pop-r3-" + i, String.format("pr%09d", i), "Pop " + i, "PopArt " + i, "C", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
            trackRepository.save(new TrackEntity("dp-r3-" + i, String.format("dr%09d", i), "Phonk " + i, "PhonkArt " + i, "C", Categoria.DRIFT_PHONK, "Phonk", 14, "YOUTUBE_API"));
        }

        // Aunque el usuario tenga más likes históricos en POP, al poner un tema DRIFT_PHONK los 12 cuadros pasan 100% a DRIFT_PHONK
        service.registrarVoto("fredy-r3", "pop-r3-1", TipoVoto.LIKE, null, "pop-r3-2");
        service.registrarVoto("fredy-r3", "pop-r3-3", TipoVoto.LIKE, null, "pop-r3-2");

        EstadoRecomendacion escuchandoPop = service.obtenerEstado("fredy-r3", null, "pop-r3-2");
        assertTrue(escuchandoPop.cola().stream().limit(12).allMatch(t -> t.categoria() == Categoria.POP));

        EstadoRecomendacion escuchandoPhonk = service.obtenerEstado("fredy-r3", null, "dp-r3-1");
        var top12Phonk = escuchandoPhonk.cola().stream().filter(t -> !t.id().equals("dp-r3-1")).limit(12).toList();
        assertEquals(12, top12Phonk.size());
        assertTrue(top12Phonk.stream().allMatch(t -> t.categoria() == Categoria.DRIFT_PHONK));
    }

    @Test
    void priorizaCuraduriaGeminiYSemillaActualSobreSemillasViejasDistintas() {
        trackRepository.save(new TrackEntity("mj-now", "mjNow000001", "Michael Jackson - Beat It", "Michael Jackson", "VEVO", Categoria.POP, "Resultado de búsqueda", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("ia-1", "ia000000001", "Prince - Kiss", "Prince", "VEVO", Categoria.POP, "Gemini IA · Funk pop 80s", 13, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("mj-sim", "ms000000001", "Lionel Richie - All Night Long", "Lionel Richie", "VEVO", Categoria.POP, "Porque escuchás Michael Jackson", 13, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("miley-old", "mo000000001", "Taylor Swift - Blank Space", "Taylor Swift", "VEVO", Categoria.POP, "Porque escuchás Miley Cyrus", 14, "YOUTUBE_API"));

        EstadoRecomendacion estado = service.obtenerEstado("fredy-ia", null, "mj-now");
        var top3 = estado.cola().stream().filter(t -> !t.id().equals("mj-now")).limit(3).toList();

        assertEquals("ia-1", top3.get(0).id());
        assertEquals("mj-sim", top3.get(1).id());
        assertEquals("miley-old", top3.get(2).id());
    }

    @Test
    void escuchaAcumulaSegundosYReproduccionesPorUsuario() {
        TrackEscuchadaDto primero = service.registrarEscucha("user-a", "p1", 60, false);
        assertEquals(60L, primero.segundosEscuchados());
        assertEquals(0, primero.reproducciones());

        TrackEscuchadaDto segundo = service.registrarEscucha("user-a", "p1", 60, true);
        assertEquals(120L, segundo.segundosEscuchados());
        assertEquals(1, segundo.reproducciones());

        service.registrarEscucha("user-b", "p2", 90, true);

        EstadoRecomendacion estadoA = service.obtenerEstado("user-a", null, null);
        assertEquals(2L, estadoA.minutosEscuchadosTotales());
        assertEquals(1, estadoA.topEscuchadas().size());
        assertEquals("p1", estadoA.topEscuchadas().get(0).id());
        assertEquals(120L, estadoA.topEscuchadas().get(0).segundosEscuchados());
        assertEquals(1, estadoA.topEscuchadas().get(0).reproducciones());

        List<TrackEscuchadaDto> topB = service.obtenerTopEscuchadas("user-b");
        assertEquals(1, topB.size());
        assertEquals("p2", topB.get(0).id());
        assertEquals(90L, topB.get(0).segundosEscuchados());
        assertEquals(1, topB.get(0).reproducciones());

        EstadoRecomendacion estadoB = service.obtenerEstado("user-b", null, null);
        assertEquals(1L, estadoB.minutosEscuchadosTotales());
    }

    @Test
    void escuchaRechazaValoresInvalidos() {
        assertThrows(IllegalArgumentException.class, () -> service.registrarEscucha("user-val", "p1", 0, false));
        assertThrows(IllegalArgumentException.class, () -> service.registrarEscucha("user-val", "p1", -15, true));

        TrackEscuchadaDto capado = service.registrarEscucha("user-val", "p1", 600, true);
        assertEquals(120L, capado.segundosEscuchados());
        assertEquals(1, capado.reproducciones());
    }

    @Test
    void tiempoEscuchadoPriorizaArtistaYGeneroSinAfectarLikesExactos() {
        trackRepository.save(new TrackEntity("dl-1", "dl000000001", "Dua Lipa - Levitating", "Dua Lipa", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("dl-2", "dl000000002", "Dua Lipa - Don't Start Now", "Dua Lipa", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("dl-3", "dl000000003", "Dua Lipa - Houdini", "Dua Lipa", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("pop-other", "po000000001", "Katy Perry - Roar", "Katy Perry", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));

        service.registrarEscucha("user-tiempo", "dl-1", 100, false);
        service.registrarEscucha("user-tiempo", "dl-1", 100, false);
        service.registrarEscucha("user-tiempo", "dl-1", 100, true);

        EstadoRecomendacion estado = service.obtenerEstado("user-tiempo", null, null);

        assertTrue(estado.artistasFavoritos().stream().anyMatch(a -> a.equalsIgnoreCase("Dua Lipa")));
        assertEquals(Categoria.POP, estado.actual().categoria());
        assertEquals("Dua Lipa", estado.actual().artista());
        assertEquals("Dua Lipa", estado.cola().get(0).artista());
        assertNotEquals("dl-1", estado.cola().get(0).id());

        // La afinidad exacta basada en LIKEs/DISLIKEs no debe alterarse por el tiempo escuchado
        for (Categoria c : Categoria.values()) {
            assertEquals(0, estado.afinidad().get(c));
        }
        assertTrue(estado.favoritos().isEmpty());
    }

    @Test
    void dislikeBloqueaDuplicadosDeLaMismaCancionYPenalizaArtistaRechazado() {
        trackRepository.save(new TrackEntity("ak-ban-1", "ak000000001", "Akon - Bananza", "Akon", "AkonVEVO", Categoria.MIX_URBANO, "Urbano", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("ak-ban-2", "ak000000002", "Akon - Bananza [Lyrics]", "Akon", "LyricsChannel", Categoria.MIX_URBANO, "Urbano", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("ak-lon", "ak000000003", "Akon - Lonely", "Akon", "AkonVEVO", Categoria.MIX_URBANO, "Urbano", 15, "YOUTUBE_API"));
        for (int i = 1; i <= 5; i++) {
            trackRepository.save(new TrackEntity(
                    "urb-oth-" + i,
                    String.format("uo%09d", i),
                    "Urbano Art " + i + " - Hit " + i,
                    "Urbano Art " + i,
                    "UrbChannel",
                    Categoria.MIX_URBANO,
                    "Urbano",
                    14,
                    "YOUTUBE_API"
            ));
        }

        EstadoRecomendacion trasDislike = service.registrarVoto(
                "user-dislike",
                "ak-ban-1",
                TipoVoto.DISLIKE,
                Categoria.MIX_URBANO,
                "ak-ban-1"
        );

        var catalogoUrbano = service.listar("user-dislike", Categoria.MIX_URBANO);
        assertFalse(catalogoUrbano.stream().anyMatch(t -> t.id().equals("ak-ban-1")));
        assertFalse(catalogoUrbano.stream().anyMatch(t -> t.id().equals("ak-ban-2")));

        assertNotNull(trasDislike.actual());
        assertNotEquals("ak-ban-1", trasDislike.actual().id());
        assertNotEquals("ak-ban-2", trasDislike.actual().id());
        assertNotEquals("ak-lon", trasDislike.actual().id());
        assertFalse(trasDislike.cola().stream().anyMatch(t -> t.id().equals("ak-ban-1") || t.id().equals("ak-ban-2")));

        var colaSinActual = trasDislike.cola().stream()
                .filter(t -> !t.id().equals(trasDislike.actual().id()))
                .toList();
        int idxLonely = -1;
        for (int i = 0; i < colaSinActual.size(); i++) {
            if ("ak-lon".equals(colaSinActual.get(i).id())) {
                idxLonely = i;
                break;
            }
        }
        assertTrue(idxLonely >= 4, "Akon - Lonely debe quedar relegado al fondo tras los demás temas urbanos");
        assertEquals(colaSinActual.size() - 1, idxLonely);
    }

    @Test
    void colaDeduplicaVersionesRepetidasDeLaMismaCancion() {
        trackRepository.save(new TrackEntity("lu-off", "lu000000001", "Akon - Locked Up (Official Music Video) ft. Styles P", "Akon", "AkonVEVO", Categoria.MIX_URBANO, "Urbano", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("lu-dup", "lu000000002", "Locked Up", "Akon", "Topic", Categoria.MIX_URBANO, "Urbano", 14, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("urb-now", "un000000001", "Usher - Yeah!", "Usher", "UsherVEVO", Categoria.MIX_URBANO, "Urbano", 15, "YOUTUBE_API"));

        EstadoRecomendacion estado = service.obtenerEstado("user-dedup", Categoria.MIX_URBANO, "urb-now");

        long cantidadLockedUp = estado.cola().stream()
                .filter(t -> YouTubeDiscoveryService.claveCancionNormalizada(t.artista(), t.titulo()).equals("akon::locked up"))
                .count();
        assertEquals(1, cantidadLockedUp);
        assertTrue(estado.cola().stream().anyMatch(t -> t.id().equals("lu-off")));
        assertFalse(estado.cola().stream().anyMatch(t -> t.id().equals("lu-dup")));
    }

    @Test
    void detectarCategoriaRespetaArtistaConocidoAunqueSugeridaSeaOtra() {
        assertEquals(
                Categoria.POP,
                discoveryService.detectarCategoria("Lady Gaga", "Lady Gaga - Just Dance", Categoria.MIX_URBANO)
        );
        assertEquals(
                Categoria.SYNTH_PHONK,
                discoveryService.detectarCategoria("Kavinsky", "Kavinsky - Nightcall", Categoria.MIX_URBANO)
        );
    }

    @Test
    void extraerArtistaDetectaProductorEnTitulosDeRemixYLimpiaTopic() {
        assertEquals(
                "XZEEZ",
                YouTubeDiscoveryService.extraerArtistaDeTitulo("Inta Eyh - XZEEZ Remix (Nancy Ajram)", "Car Music")
        );
        assertEquals(
                "XZEEZ",
                YouTubeDiscoveryService.limpiarNombreCanalOArtista("XZEEZ - Topic")
        );
        assertEquals(
                Categoria.PHONK_HOUSE,
                discoveryService.detectarCategoria("XZEEZ", "Ploua - XZEEZ Remix", Categoria.POP)
        );
    }

    @Test
    void loginFcaneteConContrasenhaEncriptadaBCryptFuncionaYRechazaIncorrecta() {
        UsuarioEntity fcanete = usuarioRepository.findByUsuarioIgnoreCase("fcanete").orElse(null);
        assertNotNull(fcanete);
        assertTrue(fcanete.getContrasenha().startsWith("$2a$"));
        assertNotEquals("admin123", fcanete.getContrasenha());

        UsuarioEntity autenticado = authService.autenticar("fcanete", "admin123");
        assertEquals("fcanete", autenticado.getUsuario());
        assertEquals("ADMIN", autenticado.getRol());

        String token = authService.generarToken(autenticado);
        var validado = authService.validarToken("Bearer " + token);
        assertTrue(validado.isPresent());
        assertEquals("fcanete", validado.get().getUsuario());

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> authService.autenticar("fcanete", "clave-incorrecta")
        );
        assertEquals("Los datos no son correctos.", error.getMessage());
    }

    @Test
    void registroNuevoUsuarioEncriptaClaveYAislaRecomendacionesDeFcanete() {
        UsuarioEntity maria = authService.registrar(new RegistroRequest(
                "María López",
                "maria26",
                "maria26@example.com",
                "clave123",
                "clave123"
        ));
        assertEquals("maria26", maria.getUsuario());
        assertTrue(maria.getContrasenha().startsWith("$2a$"));
        assertNotEquals("clave123", maria.getContrasenha());

        trackRepository.save(new TrackEntity(
                "pop-iso-1",
                "pi000000001",
                "Dua Lipa - Houdini",
                "Dua Lipa",
                "DuaLipaVEVO",
                Categoria.POP,
                "Pop",
                15,
                "YOUTUBE_API"
        ));

        service.registrarVoto("fcanete", "pop-iso-1", TipoVoto.LIKE, null, "pop-iso-1");
        service.registrarVoto("maria26", "p6", TipoVoto.LIKE, null, "p6");

        EstadoRecomendacion estadoFcanete = service.obtenerEstado("fcanete", null, null);
        EstadoRecomendacion estadoMaria = service.obtenerEstado("maria26", null, null);

        assertEquals(2, estadoFcanete.afinidad().get(Categoria.POP));
        assertEquals(0, estadoFcanete.afinidad().get(Categoria.DARK_PHONK));
        assertTrue(estadoFcanete.favoritos().stream().anyMatch(t -> t.id().equals("pop-iso-1")));
        assertFalse(estadoFcanete.favoritos().stream().anyMatch(t -> t.id().equals("p6")));

        assertEquals(2, estadoMaria.afinidad().get(Categoria.DARK_PHONK));
        assertEquals(0, estadoMaria.afinidad().get(Categoria.POP));
        assertTrue(estadoMaria.favoritos().stream().anyMatch(t -> t.id().equals("p6")));
        assertFalse(estadoMaria.favoritos().stream().anyMatch(t -> t.id().equals("pop-iso-1")));
    }

    @Test
    void parseaYouTubeMusicAutomixFiltraSemillaEInstrumentalesYPriorizaVistas() {
        String webRemixJson = """
                {"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"musicQueueRenderer":{"content":{"playlistPanelRenderer":{"contents":[
                  {"playlistPanelVideoRenderer":{"title":{"runs":[{"text":"Blinding Lights"}]},"longBylineText":{"runs":[{"text":"The Weeknd"}]},"lengthText":{"runs":[{"text":"3:20"}]},"videoId":"seed1111111","shortBylineText":{"runs":[{"text":"The Weeknd"}]},"navigationEndpoint":{"watchEndpoint":{"videoId":"seed1111111"}},"menu":{"menuRenderer":{"accessibility":{"accessibilityData":{"label":"4.5B views"}}}}}},
                  {"playlistPanelVideoRenderer":{"title":{"runs":[{"text":"Starboy (Instrumental)"}]},"shortBylineText":{"runs":[{"text":"The Weeknd"}]},"lengthText":{"runs":[{"text":"3:50"}]},"videoId":"inst1111111","longBylineText":{"runs":[{"text":"The Weeknd \\u2022 12M views"}]}}},
                  {"playlistPanelVideoRenderer":{"title":{"runs":[{"text":"Save Your Tears"}]},"shortBylineText":{"runs":[{"text":"The Weeknd"}]},"lengthText":{"runs":[{"text":"3:35"}]},"videoId":"hit11111111","longBylineText":{"runs":[{"text":"The Weeknd"},{"text":" • "},{"text":"1.8B views"}]}}},
                  {"playlistPanelVideoRenderer":{"title":{"runs":[{"text":"Levitating"}]},"shortBylineText":{"runs":[{"text":"Dua Lipa"}]},"lengthText":{"simpleText":"3:23"},"videoId":"hit22222222","longBylineText":{"runs":[{"text":"Dua Lipa"},{"text":" • "},{"text":"1.8B views"}]}}}
                ]}}}}]}}}}}}
                """;

        List<TrackEntity> resultados = discoveryService.parsearRespuestaYouTubeMusicNext(
                webRemixJson,
                "seed1111111",
                "The Weeknd",
                Categoria.POP,
                10
        );

        assertEquals(2, resultados.size());
        TrackEntity primero = resultados.get(0);
        TrackEntity segundo = resultados.get(1);

        assertEquals("hit11111111", primero.getYoutubeId());
        assertEquals("The Weeknd - Save Your Tears", primero.getTitulo());
        assertEquals("YouTube Mix · Más de The Weeknd", primero.getEtiqueta());
        assertEquals(18, primero.getPuntajeBase());
        assertEquals("YOUTUBE_MIX", primero.getOrigen());
        assertEquals(Categoria.POP, primero.getCategoria());

        assertEquals("hit22222222", segundo.getYoutubeId());
        assertEquals("Dua Lipa - Levitating", segundo.getTitulo());
        assertEquals("YouTube Mix · Afín a The Weeknd", segundo.getEtiqueta());
        assertEquals(18, segundo.getPuntajeBase());
        assertEquals("YOUTUBE_MIX", segundo.getOrigen());
        assertEquals(Categoria.POP, segundo.getCategoria());
    }

    @Test
    void fatigaDeImpresionesRotaTop12YSintoniaFiltraConocidasODescubrir() {
        trackRepository.save(new TrackEntity("pop-now-v4", "pn000000001", "Neutral Anchor - Song", "Neutral Anchor", "VEVO", Categoria.POP, "Pop", 14, "YOUTUBE_API"));
        for (int i = 1; i <= 4; i++) {
            trackRepository.save(new TrackEntity(
                    "like-c-" + i,
                    String.format("lc%09d", i),
                    "Conocida Pop " + i + " - Liked Hit",
                    "Conocida Pop " + i,
                    "VEVO",
                    Categoria.POP,
                    "Pop",
                    14,
                    "YOUTUBE_API"
            ));
            trackRepository.save(new TrackEntity(
                    "cola-c-" + i,
                    String.format("cc%09d", i),
                    "Conocida Pop " + i + " - Queue Hit",
                    "Conocida Pop " + i,
                    "VEVO",
                    Categoria.POP,
                    "Pop",
                    14,
                    "YOUTUBE_API"
            ));
        }
        for (int i = 1; i <= 12; i++) {
            trackRepository.save(new TrackEntity(
                    "nueva-p-" + i,
                    String.format("np%09d", i),
                    "Nueva Pop " + i + " - Fresh Hit",
                    "Nueva Pop " + i,
                    "VEVO",
                    Categoria.POP,
                    "Pop",
                    14,
                    "YOUTUBE_API"
            ));
        }

        for (int i = 1; i <= 4; i++) {
            service.registrarVoto("user-v4-sint", "like-c-" + i, TipoVoto.LIKE, Categoria.POP, "pop-now-v4");
        }

        EstadoRecomendacion conocidas = service.obtenerEstado("user-v4-sint", Categoria.POP, "pop-now-v4", "CONOCIDAS");
        Set<String> top4Conocidas = conocidas.cola().stream()
                .limit(4)
                .map(t -> t.id())
                .collect(Collectors.toSet());
        assertEquals(Set.of("cola-c-1", "cola-c-2", "cola-c-3", "cola-c-4"), top4Conocidas);

        EstadoRecomendacion descubrir = service.obtenerEstado("user-v4-sint", Categoria.POP, "pop-now-v4", "DESCUBRIR");
        List<String> top12Descubrir = descubrir.cola().stream().limit(12).map(t -> t.id()).toList();
        assertEquals(12, top12Descubrir.size());
        assertTrue(top12Descubrir.stream().allMatch(id -> id.startsWith("nueva-p-")));

        List<String> top12Llamada1 = service.obtenerEstado("user-v4-fatiga", Categoria.POP, "pop-now-v4", "EQUILIBRADO")
                .cola().stream().limit(12).map(t -> t.id()).toList();
        service.obtenerEstado("user-v4-fatiga", Categoria.POP, "pop-now-v4", "EQUILIBRADO");
        service.obtenerEstado("user-v4-fatiga", Categoria.POP, "pop-now-v4", "EQUILIBRADO");
        List<String> top12Llamada4 = service.obtenerEstado("user-v4-fatiga", Categoria.POP, "pop-now-v4", "EQUILIBRADO")
                .cola().stream().limit(12).map(t -> t.id()).toList();

        assertEquals(12, top12Llamada1.size());
        assertEquals(12, top12Llamada4.size());
        assertNotEquals(Set.copyOf(top12Llamada1), Set.copyOf(top12Llamada4));
    }

    @Test
    void quickSkipPenalizaArtistaConReboteTemprano() {
        trackRepository.save(new TrackEntity("pop-qs-now", "qn000000001", "Anchor QS - Track", "Anchor QS", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("qs-b1", "qb000000001", "Bounce Artist - Song 1", "Bounce Artist", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("qs-b2", "qb000000002", "Bounce Artist - Song 2", "Bounce Artist", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("qs-b3", "qb000000003", "Bounce Artist - Song 3", "Bounce Artist", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));
        trackRepository.save(new TrackEntity("qs-clean", "qc000000001", "Clean Artist - Good Song", "Clean Artist", "VEVO", Categoria.POP, "Pop", 15, "YOUTUBE_API"));

        service.registrarVoto("user-qs", "qs-b1", TipoVoto.SKIP, Categoria.POP, "qs-b1");
        service.registrarVoto("user-qs", "qs-b2", TipoVoto.SKIP, Categoria.POP, "qs-b2");

        EstadoRecomendacion estado = service.obtenerEstado("user-qs", Categoria.POP, "pop-qs-now");
        int idxClean = -1;
        int idxBounce = -1;
        for (int i = 0; i < estado.cola().size(); i++) {
            String id = estado.cola().get(i).id();
            if ("qs-clean".equals(id)) idxClean = i;
            if ("qs-b3".equals(id)) idxBounce = i;
        }

        assertTrue(idxClean >= 0);
        assertTrue(idxBounce >= 0);
        assertTrue(idxClean < idxBounce, "El artista sin quick-skips debe quedar por encima del artista con 2 rebotes tempranos");
    }
}
