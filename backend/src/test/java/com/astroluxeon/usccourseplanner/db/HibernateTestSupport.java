package com.astroluxeon.usccourseplanner.db;

import jakarta.persistence.Entity;
import org.hibernate.SessionFactory;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.cfg.Configuration;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a plain Hibernate SessionFactory for database tests, without starting Spring.
 * Uses the same settings as application.yaml (naming strategy, UUIDs as CHAR(36)),
 * and every @Entity in the model package, so new entities are picked up automatically.
 */
final class HibernateTestSupport {

    private static final String MODEL_PACKAGE = "com.astroluxeon.usccourseplanner.model";

    private HibernateTestSupport() {}

    static List<Class<?>> entityClasses() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        List<Class<?>> classes = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents(MODEL_PACKAGE)) {
            try {
                classes.add(Class.forName(definition.getBeanClassName()));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
        return classes;
    }

    /** @param schemaAction "create-drop" for H2, "validate" or "none" for MySQL */
    static SessionFactory build(String url, String user, String password, String schemaAction) {
        Configuration cfg = new Configuration();
        entityClasses().forEach(cfg::addAnnotatedClass);
        cfg.setProperty("jakarta.persistence.jdbc.url", url);
        cfg.setProperty("jakarta.persistence.jdbc.user", user);
        cfg.setProperty("jakarta.persistence.jdbc.password", password == null ? "" : password);
        cfg.setProperty("hibernate.hbm2ddl.auto", schemaAction);
        cfg.setProperty("hibernate.physical_naming_strategy", CamelCaseToUnderscoresNamingStrategy.class.getName());
        cfg.setProperty("hibernate.type.preferred_uuid_jdbc_type", "CHAR");
        cfg.setProperty("hibernate.type.java_time_use_direct_jdbc", "true");
        cfg.setProperty("hibernate.jdbc.time_zone", "UTC");
        return cfg.buildSessionFactory();
    }

    static SessionFactory inMemoryH2() {
        String url = "jdbc:h2:mem:planner_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1";
        return build(url, "sa", "", "create-drop");
    }
}
