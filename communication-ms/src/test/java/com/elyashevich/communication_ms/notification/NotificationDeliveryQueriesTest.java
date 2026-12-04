package com.elyashevich.communication_ms.notification;

import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.repository.NotificationDeliveryRepository;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

class NotificationDeliveryQueriesTest {

    @Test
    void repositoryMutationQueriesMatchEntityMapping() {
        // Validate HQL and entity properties without opening a database connection.
        try (var factory = new Configuration()
            .addAnnotatedClass(NotificationDelivery.class)
            .setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
            .setProperty("hibernate.boot.allow_jdbc_metadata_access", "false")
            .setProperty("hibernate.hbm2ddl.auto", "none")
            .buildSessionFactory();
             var session = factory.openSession()) {
            for (var method : NotificationDeliveryRepository.class.getDeclaredMethods()) {
                Query query = method.getAnnotation(Query.class);
                if (query != null && !query.nativeQuery()) {
                    session.createMutationQuery(query.value());
                }
            }
        }
    }
}
