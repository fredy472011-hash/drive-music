package com.fredy.drivemusic.repository;

import com.fredy.drivemusic.entity.TiempoEscuchaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TiempoEscuchaRepository extends JpaRepository<TiempoEscuchaEntity, Long> {

    Optional<TiempoEscuchaEntity> findByUsuarioIdAndTrackId(String usuarioId, String trackId);

    List<TiempoEscuchaEntity> findByUsuarioIdOrderBySegundosEscuchadosDesc(String usuarioId);
}
