package com.fredy.drivemusic.controller;

import com.fredy.drivemusic.model.AgregarTrackRequest;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.DescubrirResponse;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.Track;
import com.fredy.drivemusic.model.VotoRequest;
import com.fredy.drivemusic.service.CatalogoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/tracks")
public class TrackController {

    private final CatalogoService catalogoService;
    private final Object descubrimientoLock = new Object();

    public TrackController(CatalogoService catalogoService) {
        this.catalogoService = catalogoService;
    }

    @GetMapping
    public List<Track> listar(
            Authentication authentication,
            @RequestParam(required = false) Categoria categoria) {
        return catalogoService.listar(AuthController.resolverUsuarioId(authentication), categoria);
    }

    @GetMapping("/estado")
    public EstadoRecomendacion estado(
            Authentication authentication,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) String actualId) {
        return catalogoService.obtenerEstado(
                AuthController.resolverUsuarioId(authentication),
                categoria,
                actualId
        );
    }

    @PostMapping("/{id}/voto")
    public EstadoRecomendacion votar(
            Authentication authentication,
            @PathVariable String id,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) String actualId,
            @Valid @RequestBody VotoRequest voto) {
        return catalogoService.registrarVoto(
                AuthController.resolverUsuarioId(authentication),
                id,
                voto.tipo(),
                categoria,
                actualId
        );
    }

    @PostMapping
    public ResponseEntity<Track> agregar(
            Authentication authentication,
            @Valid @RequestBody AgregarTrackRequest request) {
        Track creado = catalogoService.agregarDesdeUrl(
                AuthController.resolverUsuarioId(authentication),
                request
        );
        return ResponseEntity.created(URI.create("/api/tracks/" + creado.id())).body(creado);
    }

    @PostMapping("/descubrir")
    public DescubrirResponse descubrir(
            Authentication authentication,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) String consulta,
            @RequestParam(required = false) String actualId,
            @RequestParam(required = false) String rotarIds) {
        synchronized (descubrimientoLock) {
            return catalogoService.descubrirNuevos(
                    AuthController.resolverUsuarioId(authentication),
                    categoria,
                    consulta,
                    actualId,
                    rotarIds
            );
        }
    }
}
