package com.fredy.drivemusic.repository;

import com.fredy.drivemusic.entity.InteraccionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InteraccionRepository extends JpaRepository<InteraccionEntity, Long> {
    List<InteraccionEntity> findByUsuarioIdOrderByCreadoEnDesc(String usuarioId);
}
