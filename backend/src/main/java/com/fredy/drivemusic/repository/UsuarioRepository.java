package com.fredy.drivemusic.repository;

import com.fredy.drivemusic.entity.UsuarioEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<UsuarioEntity, Long> {

    Optional<UsuarioEntity> findByUsuarioIgnoreCase(String usuario);

    Optional<UsuarioEntity> findByEmailIgnoreCase(String email);

    boolean existsByUsuarioIgnoreCase(String usuario);

    boolean existsByEmailIgnoreCase(String email);
}
