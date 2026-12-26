package com.fredy.drivemusic.service;

import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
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
}
