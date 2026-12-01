package com.fateway.gateway;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Test d'integration : charge tout le contexte Spring -> necessite MySQL et Consul demarres.
// Desactive pour que "mvn package" (lance dans le Dockerfile) passe sans infrastructure ;
// la logique est couverte par les tests unitaires Mockito / MockMvc.
@Disabled("Necessite MySQL + Consul demarres (voir docker-compose.yml)")
@SpringBootTest
class GatewayApplicationTests {

    @Test
    void contextLoads() {
    }

}
