package com.fredy.drivemusic.entity;

import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(
        name = "interacciones",
        indexes = {
                @Index(name = "idx_interaccion_usuario_track", columnList = "usuario_id, track_id")
        }
)
public class InteraccionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, length = 80)
    private String usuarioId;

    @Column(name = "track_id", nullable = false, length = 40)
    private String trackId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoVoto tipo;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    protected InteraccionEntity() {
    }

    public InteraccionEntity(String usuarioId, String trackId, TipoVoto tipo) {
        this.usuarioId = usuarioId;
        this.trackId = trackId;
        this.tipo = tipo;
        this.creadoEn = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getUsuarioId() {
        return usuarioId;
    }

    public String getTrackId() {
        return trackId;
    }

    public TipoVoto getTipo() {
        return tipo;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }
}
