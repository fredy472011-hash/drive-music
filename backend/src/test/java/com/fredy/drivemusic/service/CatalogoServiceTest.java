package com.fredy.drivemusic.service;

import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogoServiceTest {

    @Test
    void likeSubeAfinidadDeSuCategoriaYAvanzaAlSiguiente() {
        CatalogoService service = new CatalogoService();
        EstadoRecomendacion inicial = service.obtenerEstado(null, null);
        assertNotNull(inicial.actual());

        String idActual = inicial.actual().id();
        Categoria catActual = inicial.actual().categoria();

        EstadoRecomendacion siguiente = service.registrarVoto(idActual, TipoVoto.LIKE, null);

        assertEquals(2, siguiente.afinidad().get(catActual));
        assertNotNull(siguiente.actual());
        assertNotEquals(idActual, siguiente.actual().id());
    }

    @Test
    void dislikeExcluyeElVideoDelCatalogo() {
        CatalogoService service = new CatalogoService();
        String id = service.listar(null).get(0).id();

        service.registrarVoto(id, TipoVoto.DISLIKE, null);

        boolean sigueEnCatalogo = service.listar(null).stream().anyMatch(t -> t.id().equals(id));
        assertTrue(!sigueEnCatalogo);
    }

    @Test
    void extraeYoutubeIdDeDistintosFormatos() {
        assertEquals("9j3mEUh7QV4", CatalogoService.extraerYoutubeId("https://www.youtube.com/watch?v=9j3mEUh7QV4"));
        assertEquals("4xDzrJKXOOY", CatalogoService.extraerYoutubeId("https://youtu.be/4xDzrJKXOOY?si=abc"));
        assertEquals("vv-yqq2pwOo", CatalogoService.extraerYoutubeId("vv-yqq2pwOo"));
        assertThrows(IllegalArgumentException.class, () -> CatalogoService.extraerYoutubeId("https://google.com"));
    }
}
