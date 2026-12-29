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
import jakarta.servlet.http.HttpServletRequest;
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
    private final AuthController authController;
    private final OAuth2AuthorizedClientService authorizedClientService;
    private final Object descubrimientoLock = new Object();

    public TrackController(
            CatalogoService catalogoService,
            AuthController authController,
            ObjectProvider<OAuth2AuthorizedClientService> authorizedClientService) {
        this.catalogoService = catalogoService;
        this.authController = authController;
        this.authorizedClientService = authorizedClientService.getIfAvailable();
    }

    @GetMapping
    public List<Track> listar(
            HttpServletRequest request,
            Authentication authentication,
            @RequestParam(required = false) Categoria categoria) {
        String usuarioId = authController.exigirUsuarioId(request, authentication);
        return catalogoService.listar(usuarioId, categoria);
    }

    @GetMapping("/estado")
    public EstadoRecomendacion estado(
            HttpServletRequest request,
            Authentication authentication,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) String actualId,
            @RequestParam(required = false) String sintonia) {
        String usuarioId = authController.exigirUsuarioId(request, authentication);
        return catalogoService.obtenerEstado(usuarioId, categoria, actualId, sintonia);
    }

    @PostMapping("/{id}/voto")
    public EstadoRecomendacion votar(
            HttpServletRequest request,
            Authentication authentication,
            @PathVariable String id,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) String actualId,
            @RequestParam(required = false) String sintonia,
            @Valid @RequestBody VotoRequest voto) {
        String usuarioId = authController.exigirUsuarioId(request, authentication);
        return catalogoService.registrarVoto(
                usuarioId,
                id,
                voto.tipo(),
                categoria,
                actualId,
                sintonia
        );
    }

    @PostMapping("/{id}/escucha")
    public TrackEscuchadaDto registrarEscucha(
            HttpServletRequest httpRequest,
            Authentication authentication,
            @PathVariable String id,
            @Valid @RequestBody EscuchaRequest request) {
        String usuarioId = authController.exigirUsuarioId(httpRequest, authentication);
        return catalogoService.registrarEscucha(
                usuarioId,
                id,
                request.segundos(),
                request.completa()
        );
    }

    @GetMapping("/top-escuchadas")
    public List<TrackEscuchadaDto> topEscuchadas(
            HttpServletRequest request,
            Authentication authentication) {
        String usuarioId = authController.exigirUsuarioId(request, authentication);
        return catalogoService.obtenerTopEscuchadas(usuarioId);
    }

    @PostMapping
    public ResponseEntity<Track> agregar(
            HttpServletRequest httpRequest,
            Authentication authentication,
            @Valid @RequestBody AgregarTrackRequest request) {
        String usuarioId = authController.exigirUsuarioId(httpRequest, authentication);
        Track creado = catalogoService.agregarDesdeUrl(usuarioId, request);
        return ResponseEntity.created(URI.create("/api/tracks/" + creado.id())).body(creado);
    }

    @PostMapping("/descubrir")
    public DescubrirResponse descubrir(
            HttpServletRequest request,
            Authentication authentication,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) String consulta,
            @RequestParam(required = false) String actualId,
            @RequestParam(required = false) String rotarIds,
            @RequestParam(required = false) String sintonia) {
        String usuarioId = authController.exigirUsuarioId(request, authentication);
        synchronized (descubrimientoLock) {
            return catalogoService.descubrirNuevos(
                    usuarioId,
                    categoria,
                    consulta,
                    actualId,
                    rotarIds,
                    sintonia
            );
        }
    }

    @PostMapping("/sincronizar-youtube")
    public DescubrirResponse sincronizarYoutube(
            HttpServletRequest request,
            Authentication authentication,
            @RequestParam(required = false) String actualId) {
        String usuarioId = authController.exigirUsuarioId(request, authentication);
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
                    usuarioId,
                    client.getAccessToken().getTokenValue(),
                    actualId
            );
        }
    }
}
