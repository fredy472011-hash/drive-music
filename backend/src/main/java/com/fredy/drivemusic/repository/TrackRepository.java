package com.fredy.drivemusic.repository;

import com.fredy.drivemusic.entity.TrackEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TrackRepository extends JpaRepository<TrackEntity, String> {
    boolean existsByYoutubeId(String youtubeId);

    Optional<TrackEntity> findByYoutubeId(String youtubeId);
}
