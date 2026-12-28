package com.fredy.drivemusic.controller;

import com.fredy.drivemusic.model.AgregarTrackRequest;
import com.fredy.drivemusic.model.Categoria;
import com.fredy.drivemusic.model.DescubrirResponse;
import com.fredy.drivemusic.model.EscuchaRequest;
import com.fredy.drivemusic.model.EstadoRecomendacion;
import com.fredy.drivemusic.model.Track;
import com.fredy.drivemusic.model.TrackEscuchadaDto;
import com.fredy.drivemusic.model.VotoRequest;
import com.fredy.drivemusic.service.CatalogoService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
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
    private final OAuth2AuthorizedClientService authorizedClientService;
    private final Object descubrimientoLock = new Object();

    public TrackController(
            CatalogoService catalogoService,
            ObjectProvider<OAuth2AuthorizedClientService> authorizedClientService) {
        this.catalogoService = catalogoService;
        this.authorizedClientService = authorizedClientService.getIfAvailable();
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

    @PostMapping("/{id}/escucha")
    public TrackEscuchadaDto registrarEscucha(
            Authentication authentication,
            @PathVariable String id,
            @Valid @RequestBody EscuchaRequest request) {
        return catalogoService.registrarEscucha(
                AuthController.resolverUsuarioId(authentication),
                id,
                request.segundos(),
                request.completa()
        );
    }

    @GetMapping("/top-escuchadas")
    public List<TrackEscuchadaDto> topEscuchadas(Authentication authentication) {
        return catalogoService.obtenerTopEscuchadas(AuthController.resolverUsuarioId(authentication));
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

    @PostMapping("/sincronizar-youtube")
    public DescubrirResponse sincronizarYoutube(
            Authentication authentication,
            @RequestParam(required = false) String actualId) {
        if (!(authentication instanceof OAuth2AuthenticationToken oauthToken) || authorizedClientService == null) {
            throw new IllegalArgumentException(
                    "Iniciá sesión con tu cuenta de Google para importar tus Me gusta de YouTube"
            );
        }
        OAuth2AuthorizedClient client = authorizedClientService.loadAuthorizedClient(
                oauthToken.getAuthorizedClientRegistrationId(),
                oauthToken.getName()
        );
        if (client == null || client.getAccessToken() == null) {
            throw new IllegalArgumentException(
                    "Tu sesión de Google expiró. Volvé a iniciar sesión para sincronizar YouTube"
            );
        }
        synchronized (descubrimientoLock) {
            return catalogoService.sincronizarLikesDeCuentaYouTube(
                    AuthController.resolverUsuarioId(authentication),
                    client.getAccessToken().getTokenValue(),
                    actualId
            );
        }
    }
}
