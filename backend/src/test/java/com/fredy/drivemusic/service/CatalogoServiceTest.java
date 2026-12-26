package com.fredy.drivemusic.service;

import com.fredy.drivemusic.entity.TrackEntity;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import com.fredy.drivemusic.repository.TrackRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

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

        assertEquals(4, resp.resultadosBusqueda().size());
        assertTrue(resp.resultadosBusqueda().stream().allMatch(t -> t.artista().equals("Michael Jackson")));
        assertEquals(idActual, resp.estado().actual().id());
    }
}
