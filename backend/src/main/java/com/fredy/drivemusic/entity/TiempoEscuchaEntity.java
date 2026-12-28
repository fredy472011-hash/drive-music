package com.fredy.drivemusic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(
        name = "tiempos_escucha",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_tiempo_usuario_track", columnNames = {"usuario_id", "track_id"})
        },
        indexes = {
                @Index(name = "idx_tiempo_usuario_seg", columnList = "usuario_id, segundos_escuchados")
        }
)
public class TiempoEscuchaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, length = 80)
    private String usuarioId;

    @Column(name = "track_id", nullable = false, length = 40)
    private String trackId;

    @Column(name = "segundos_escuchados", nullable = false)
    private long segundosEscuchados;

    @Column(name = "reproducciones", nullable = false)
    private int reproducciones;

    @Column(name = "ultima_escucha", nullable = false)
    private Instant ultimaEscucha;

    protected TiempoEscuchaEntity() {
    }

    public TiempoEscuchaEntity(String usuarioId, String trackId) {
        this.usuarioId = usuarioId;
        this.trackId = trackId;
        this.segundosEscuchados = 0L;
        this.reproducciones = 0;
        this.ultimaEscucha = Instant.now();
    }

    public void sumarEscucha(int segundos, boolean completa) {
        this.segundosEscuchados += Math.max(0, segundos);
        if (completa) {
            this.reproducciones += 1;
        }
        this.ultimaEscucha = Instant.now();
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

    public long getSegundosEscuchados() {
        return segundosEscuchados;
    }

    public int getReproducciones() {
        return reproducciones;
    }

    public Instant getUltimaEscucha() {
        return ultimaEscucha;
    }
}
