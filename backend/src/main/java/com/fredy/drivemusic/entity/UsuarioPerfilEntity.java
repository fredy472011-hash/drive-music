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

    @Column(name = "afinidad_drift", nullable = false)
    private int afinidadDrift;

    @Column(name = "afinidad_house", nullable = false)
    private int afinidadHouse;

    @Column(name = "afinidad_dark", nullable = false)
    private int afinidadDark;

    @Column(name = "afinidad_synth", nullable = false)
    private int afinidadSynth;

    @Column(name = "afinidad_urbano", nullable = false, columnDefinition = "integer default 0 not null")
    private int afinidadUrbano = 0;

    @Column(name = "afinidad_pop", nullable = false, columnDefinition = "integer default 0 not null")
    private int afinidadPop = 0;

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
            case DRIFT_PHONK -> afinidadDrift;
            case PHONK_HOUSE -> afinidadHouse;
            case DARK_PHONK -> afinidadDark;
            case SYNTH_PHONK -> afinidadSynth;
            case MIX_URBANO -> afinidadUrbano;
            case POP -> afinidadPop;
        };
    }

    public void ajustarAfinidad(Categoria categoria, int delta) {
        switch (categoria) {
            case DRIFT_PHONK -> afinidadDrift = limitar(afinidadDrift + delta);
            case PHONK_HOUSE -> afinidadHouse = limitar(afinidadHouse + delta);
            case DARK_PHONK -> afinidadDark = limitar(afinidadDark + delta);
            case SYNTH_PHONK -> afinidadSynth = limitar(afinidadSynth + delta);
            case MIX_URBANO -> afinidadUrbano = limitar(afinidadUrbano + delta);
            case POP -> afinidadPop = limitar(afinidadPop + delta);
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
}
