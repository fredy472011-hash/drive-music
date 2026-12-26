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
        "spring.datasource.password="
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
}
