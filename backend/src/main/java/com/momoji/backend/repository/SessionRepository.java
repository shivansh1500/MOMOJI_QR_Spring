package com.momoji.backend.repository;

import com.momoji.backend.model.Session;
import com.momoji.backend.model.SessionStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SessionRepository extends MongoRepository<Session, String> {
    Optional<Session> findByTableIdAndStatus(String tableId, SessionStatus status);

    List<Session> findByStatus(SessionStatus status);
}
