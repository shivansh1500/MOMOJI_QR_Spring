package com.momoji.backend.repository;

import com.momoji.backend.model.MenuItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface MenuItemRepository extends MongoRepository<MenuItem, String> {
    List<MenuItem> findByIsAvailableTrue();

    long countByCategoryId(String categoryId);

    Page<MenuItem> findByCategoryId(String categoryId, Pageable pageable);

    List<MenuItem> findByIdIn(Collection<String> ids);
}
