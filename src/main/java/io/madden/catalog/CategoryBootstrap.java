package io.madden.catalog;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Makes sure the starter categories exist before anything (including the sample-data seeder) needs them. */
@Component
@Order(0)
public class CategoryBootstrap implements ApplicationRunner {
    private final CategoryService categories;
    public CategoryBootstrap(CategoryService categories) { this.categories = categories; }
    @Override public void run(ApplicationArguments args) { categories.ensureDefaults(); }
}
