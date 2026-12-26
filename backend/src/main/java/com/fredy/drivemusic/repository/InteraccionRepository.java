package com.fredy.drivemusic.repository;

import com.fredy.drivemusic.entity.InteraccionEntity;
import com.fredy.drivemusic.model.VotoRequest.TipoVoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InteraccionRepository extends JpaRepository<InteraccionEntity, Long> {
    List<InteraccionEntity> findByUsuarioIdOrderByCreadoEnDesc(String usuarioId);

    boolean existsByUsuarioIdAndTrackIdAndTipo(String usuarioId, String trackId, TipoVoto tipo);

    long deleteByUsuarioIdAndTrackIdAndTipo(String usuarioId, String trackId, TipoVoto tipo);
}
