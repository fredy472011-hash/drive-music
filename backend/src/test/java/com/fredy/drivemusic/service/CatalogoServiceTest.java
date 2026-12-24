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
    void likeSubeAfinidadDeSuCategoriaYGuardaFavorito() {
        EstadoRecomendacion inicial = service.obtenerEstado("test-user", null, null);
        assertNotNull(inicial.actual());

        String idActual = inicial.actual().id();
        Categoria catActual = inicial.actual().categoria();

        EstadoRecomendacion siguiente = service.registrarVoto("test-user", idActual, TipoVoto.LIKE, null);

        assertEquals(2, siguiente.afinidad().get(catActual));
        assertFalse(siguiente.favoritos().isEmpty());
        assertNotEquals(idActual, siguiente.actual().id());
    }

    @Test
    void dislikeExcluyeElVideoParaEseUsuario() {
        String id = service.listar("test-user", null).get(0).id();

        service.registrarVoto("test-user", id, TipoVoto.DISLIKE, null);

        boolean sigueEnCatalogo = service.listar("test-user", null).stream().anyMatch(t -> t.id().equals(id));
        assertFalse(sigueEnCatalogo);
    }

    @Test
    void extraeYoutubeIdDeDistintosFormatos() {
        assertEquals("9j3mEUh7QV4", CatalogoService.extraerYoutubeId("https://www.youtube.com/watch?v=9j3mEUh7QV4"));
        assertEquals("4xDzrJKXOOY", CatalogoService.extraerYoutubeId("https://youtu.be/4xDzrJKXOOY?si=abc"));
        assertEquals("vv-yqq2pwOo", CatalogoService.extraerYoutubeId("vv-yqq2pwOo"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoService.extraerYoutubeId("https://google.com"));
    }
}
