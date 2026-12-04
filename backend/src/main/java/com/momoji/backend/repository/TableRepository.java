package com.momoji.backend.repository;

import com.momoji.backend.model.TableEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface TableRepository extends MongoRepository<TableEntity, String> {
    Optional<TableEntity> findFirstByIsActiveTrueOrderByTableNumberAsc();

    Optional<TableEntity> findByQrTokenAndIsActiveTrue(String qrToken);

    Optional<TableEntity> findByTableNumber(Integer tableNumber);

    List<TableEntity> findAllByOrderByTableNumberAsc();
}
