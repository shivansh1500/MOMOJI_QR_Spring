package com.momoji.backend.repository;

import com.momoji.backend.model.Category;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface CategoryRepository extends MongoRepository<Category, String> {
    List<Category> findAllByOrderByDisplayOrderAsc();
}
