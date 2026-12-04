package com.momoji.backend.config;

import com.momoji.backend.model.Admin;
import com.momoji.backend.model.MenuItem;
import com.momoji.backend.model.Session;
import com.momoji.backend.model.TableEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;

@Configuration
@EnableMongoAuditing
public class MongoConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoConfig.class);

    @Bean
    @org.springframework.core.annotation.Order(1)
    public CommandLineRunner ensureMongoIndexes(MongoTemplate mongoTemplate) {
        return args -> {
            ensureIndexSafely(mongoTemplate.indexOps(Admin.class),
                    new Index().on("email", Sort.Direction.ASC).unique());

            ensureIndexSafely(mongoTemplate.indexOps(TableEntity.class),
                    new Index().on("tableNumber", Sort.Direction.ASC).unique());
            ensureIndexSafely(mongoTemplate.indexOps(TableEntity.class),
                    new Index().on("qrToken", Sort.Direction.ASC).unique());

            ensureIndexSafely(mongoTemplate.indexOps(MenuItem.class),
                    new Index().on("categoryId", Sort.Direction.ASC).on("isAvailable", Sort.Direction.ASC));

            ensureIndexSafely(mongoTemplate.indexOps(com.momoji.backend.model.Order.class),
                    new Index().on("sessionId", Sort.Direction.ASC));
            ensureIndexSafely(mongoTemplate.indexOps(com.momoji.backend.model.Order.class),
                    new Index().on("tableId", Sort.Direction.ASC));
            ensureIndexSafely(mongoTemplate.indexOps(com.momoji.backend.model.Order.class),
                    new Index().on("status", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC));
            ensureIndexSafely(mongoTemplate.indexOps(com.momoji.backend.model.Order.class),
                    new Index().on("tableId", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC));

            PartialIndexFilter activeFilter =
                    PartialIndexFilter.of(Criteria.where("status").is("ACTIVE"));
            Index sessionPartialUnique = new Index()
                    .on("tableId", Sort.Direction.ASC)
                    .on("status", Sort.Direction.ASC)
                    .unique()
                    .partial(activeFilter);
            ensureIndexSafely(mongoTemplate.indexOps(Session.class), sessionPartialUnique);

            log.info("MongoDB indexes ensured (including partial unique index on sessions).");
        };
    }

    private void ensureIndexSafely(IndexOperations ops, Index index) {
        try {
            ops.ensureIndex(index);
        } catch (Exception ex) {
            log.warn("Index ensure warning (may already exist with different name/options): {}", ex.getMessage());
        }
    }
}
