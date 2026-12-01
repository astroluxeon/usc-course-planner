package com.astroluxeon.usccourseplanner.service.catalog;

import com.astroluxeon.usccourseplanner.service.CourseDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;

/**
 * Imports catalog files when the app starts, if catalog.load-on-startup=true.
 *
 * application.properties:
 *   catalog.load-on-startup=true
 *   catalog.files=classpath:catalog/catalog.json
 *
 * catalog.files is comma-separated (one file per term), imported in order.
 * Imports are upserts, so restarting with an unchanged file changes nothing.
 */
@Component
@ConditionalOnProperty(name = "catalog.load-on-startup", havingValue = "true")
public class CatalogStartupLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogStartupLoader.class);

    private final CourseDataService courseDataService;
    private final ResourceLoader resourceLoader;
    private final List<String> files;

    public CatalogStartupLoader(CourseDataService courseDataService,
                                ResourceLoader resourceLoader,
                                @Value("${catalog.files:classpath:catalog/catalog.json}") List<String> files) {
        this.courseDataService = courseDataService;
        this.resourceLoader = resourceLoader;
        this.files = files;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        for (String location : files) {
            Resource resource = resourceLoader.getResource(location.trim());
            if (!resource.exists()) {
                log.warn("Catalog file {} not found, skipping", location);
                continue;
            }
            try (InputStream in = resource.getInputStream()) {
                ImportResult result = courseDataService.importCatalog(in);
                log.info("Loaded catalog {} -> {}", location, result);
            }
        }
    }
}
