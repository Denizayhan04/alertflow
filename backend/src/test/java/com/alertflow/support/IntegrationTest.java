package com.alertflow.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.alertflow.TestcontainersConfiguration;

/**
 * Entegrasyon testi: gerçek PostgreSQL 18 (Testcontainers), test profili, MockMvc.
 * Tüm testler aynı yapılandırmayı paylaşır; Spring bağlamı ve kapsayıcı bir kez açılır.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestSupportConfiguration.class })
public @interface IntegrationTest {

}
