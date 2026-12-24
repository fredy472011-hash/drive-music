package com.fredy.drivemusic.entity;

import com.fredy.drivemusic.model.Categoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "perfiles")
public class UsuarioPerfilEntity {

    @Id
    @Column(length = 80)
    private String id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 160)
    private String email;

    @Column(name = "avatar_url", length = 400)
    private String avatarUrl;

    @Column(name = "afinidad_autos", nullable = false)
    private int afinidadAutos;

    @Column(name = "afinidad_musica", nullable = false)
    private int afinidadMusica;

    @Column(name = "afinidad_autosuperacion", nullable = false)
    private int afinidadAutosuperacion;

    protected UsuarioPerfilEntity() {
    }

    public UsuarioPerfilEntity(String id, String nombre, String email, String avatarUrl) {
        this.id = id;
        this.nombre = nombre;
        this.email = email;
        this.avatarUrl = avatarUrl;
    }

    public int obtenerAfinidad(Categoria categoria) {
        return switch (categoria) {
            case AUTOS -> afinidadAutos;
            case MUSICA -> afinidadMusica;
            case AUTOSUPERACION -> afinidadAutosuperacion;
        };
    }

    public void ajustarAfinidad(Categoria categoria, int delta) {
        switch (categoria) {
            case AUTOS -> afinidadAutos = limitar(afinidadAutos + delta);
            case MUSICA -> afinidadMusica = limitar(afinidadMusica + delta);
            case AUTOSUPERACION -> afinidadAutosuperacion = limitar(afinidadAutosuperacion + delta);
        }
    }

    private int limitar(int valor) {
        return Math.max(-5, Math.min(100, valor));
    }

    public String getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public int getAfinidadAutos() {
        return afinidadAutos;
    }

    public int getAfinidadMusica() {
        return afinidadMusica;
    }

    public int getAfinidadAutosuperacion() {
        return afinidadAutosuperacion;
    }
}
