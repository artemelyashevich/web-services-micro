package com.elyashevich.communication_ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.elyashevich.communication_ms.messaging.AuditLogListener;
import com.elyashevich.communication_ms.messaging.NotificationListener;
import com.elyashevich.communication_ms.notification.dispatch.NotificationDispatcher;
import com.elyashevich.communication_ms.otp.RedisOtpService;
import com.elyashevich.communication_ms.repository.AuditLogRepository;
import com.elyashevich.communication_ms.repository.NotificationDeliveryRepository;
import com.elyashevich.utills.communication.NotificationPublisher;
import com.elyashevich.utills.otp.OtpService;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;

class CommunicationMsApplicationTest {
    @Test
    void startsWithLocalOtpOwnershipAndMockedPersistenceWithoutExternalConnections() {
        new ApplicationContextRunner().withUserConfiguration(CommunicationMsApplication.class)
            .withBean(NotificationDeliveryRepository.class, () -> mock(NotificationDeliveryRepository.class))
            .withBean(AuditLogRepository.class, () -> mock(AuditLogRepository.class))
            .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class))
            .withBean(TaskScheduler.class, () -> mock(TaskScheduler.class))
            .withPropertyValues(
                "spring.autoconfigure.exclude="
                    + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                    + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                    + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration,"
                    + "org.springframework.boot.liquibase.autoconfigure.LiquibaseAutoConfiguration",
                "spring.main.web-application-type=none",
                "spring.mail.host=mail.example.test",
                "spring.rabbitmq.dynamic=false",
                "spring.rabbitmq.listener.simple.auto-startup=false",
                "spring.rabbitmq.publisher-confirm-type=correlated",
                "spring.rabbitmq.publisher-returns=true",
                "app.communication.enabled=true",
                "app.audit.enabled=true",
                "app.grpc.port=0",
                "app.grpc.token=integration-test-grpc-shared-secret",
                "eureka.client.enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(OtpService.class);
                assertThat(context.getBean(OtpService.class)).isInstanceOf(RedisOtpService.class);
                assertThat(context).hasSingleBean(NotificationPublisher.class);
                assertThat(context).hasSingleBean(NotificationListener.class);
                assertThat(context).hasSingleBean(AuditLogListener.class);
                assertThat(context).hasSingleBean(NotificationDispatcher.class);
                assertThat(context).doesNotHaveBean(DataSource.class);
                assertThat(context).hasSingleBean(SimpleRabbitListenerContainerFactory.class);
            });
    }
}
