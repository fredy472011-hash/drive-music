package com.fredy.drivemusic.entity;

import com.fredy.drivemusic.model.Categoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "tracks")
public class TrackEntity {

    @Id
    @Column(length = 40)
    private String id;

    @Column(name = "youtube_id", nullable = false, unique = true, length = 20)
    private String youtubeId;

    @Column(nullable = false, length = 220)
    private String titulo;

    @Column(nullable = false, length = 120)
    private String artista;

    @Column(nullable = false, length = 120)
    private String canal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Categoria categoria;

    @Column(nullable = false, length = 50)
    private String etiqueta;

    @Column(name = "puntaje_base", nullable = false)
    private int puntajeBase;

    @Column(nullable = false, length = 20)
    private String origen;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    protected TrackEntity() {
    }

    public TrackEntity(
            String id,
            String youtubeId,
            String titulo,
            String artista,
            String canal,
            Categoria categoria,
            String etiqueta,
            int puntajeBase,
            String origen) {
        this.id = id;
        this.youtubeId = youtubeId;
        this.titulo = titulo;
        this.artista = artista;
        this.canal = canal;
        this.categoria = categoria;
        this.etiqueta = etiqueta;
        this.puntajeBase = puntajeBase;
        this.origen = origen;
        this.creadoEn = Instant.now();
    }

    public String getId() {
        return id;
    }

    public String getYoutubeId() {
        return youtubeId;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getArtista() {
        return artista;
    }

    public String getCanal() {
        return canal;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public int getPuntajeBase() {
        return puntajeBase;
    }

    public String getOrigen() {
        return origen;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }
}
