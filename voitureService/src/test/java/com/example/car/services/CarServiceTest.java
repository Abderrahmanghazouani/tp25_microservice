package com.example.car.services;

import com.example.car.entities.Car;
import com.example.car.entities.Client;
import com.example.car.models.CarResponse;
import com.example.car.repositories.CarRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Tests unitaires du service voiture : la base (CarRepository) et l'appel HTTP vers SERVICE-CLIENT
 * via la Gateway (RestTemplate) sont simules. On verifie l'enrichissement voiture + client et
 * l'utilisation de l'URL Docker "gateway-service" (et non localhost).
 */
@ExtendWith(MockitoExtension.class)
class CarServiceTest {

    private static final String GATEWAY = "http://gateway-service:8888/SERVICE-CLIENT";

    @Mock
    private CarRepository carRepository;

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private CarService carService;

    @BeforeEach
    void setUp() {
        // equivalent de CLIENT_SERVICE_URL dans docker-compose.yml
        ReflectionTestUtils.setField(carService, "URL", GATEWAY);
    }

    @Test
    void findAll_associeChaqueVoitureASonClient() {
        when(carRepository.findAll()).thenReturn(List.of(
                new Car(1L, "Toyota", "Yaris", "A-1-123", 1L),
                new Car(2L, "Dacia", "Logan", "B-2-456", 2L)));
        Client[] clients = {new Client(1L, "Amine SAFI", 23), new Client(2L, "Amal ALAOUI", 22)};
        when(restTemplate.getForEntity(GATEWAY + "/api/client", Client[].class))
                .thenReturn(ResponseEntity.ok(clients));

        List<CarResponse> result = carService.findAll();

        assertEquals(2, result.size());
        assertEquals("Toyota", result.get(0).getBrand());
        assertEquals("Amine SAFI", result.get(0).getClient().getNom());
        assertEquals("Amal ALAOUI", result.get(1).getClient().getNom());
        assertEquals("B-2-456", result.get(1).getMatricue());
    }

    @Test
    void findAll_clientIntrouvable_clientNull() {
        when(carRepository.findAll()).thenReturn(List.of(new Car(1L, "Renault", "Clio", "C-3-789", 42L)));
        when(restTemplate.getForEntity(GATEWAY + "/api/client", Client[].class))
                .thenReturn(ResponseEntity.ok(new Client[]{new Client(1L, "Amine SAFI", 23)}));

        assertNull(carService.findAll().get(0).getClient());
    }

    @Test
    void findById_appelleSERVICE_CLIENTviaLaGateway() throws Exception {
        when(carRepository.findById(1L)).thenReturn(Optional.of(new Car(1L, "Toyota", "Yaris", "A-1-123", 3L)));
        when(restTemplate.getForObject(GATEWAY + "/api/client/3", Client.class))
                .thenReturn(new Client(3L, "Samir RAMI", 22));

        CarResponse response = carService.findById(1L);

        assertEquals("Yaris", response.getModel());
        assertEquals("Samir RAMI", response.getClient().getNom());
        verify(restTemplate).getForObject(GATEWAY + "/api/client/3", Client.class);
    }

    @Test
    void findById_voitureInexistante_leveUneException() {
        when(carRepository.findById(99L)).thenReturn(Optional.empty());

        Exception ex = assertThrows(Exception.class, () -> carService.findById(99L));
        assertEquals("Invalid Car Id", ex.getMessage());
        verifyNoInteractions(restTemplate);
    }
}
