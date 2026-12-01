package com.example.car.controllers;

import com.example.car.entities.Client;
import com.example.car.models.CarResponse;
import com.example.car.services.CarService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Tests de la couche web du service voiture (endpoints /api/car). */
@ExtendWith(MockitoExtension.class)
class CarControllerTest {

    @Mock
    private CarService carService;

    @InjectMocks
    private CarController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void getAll_renvoieLesVoituresEnrichies() throws Exception {
        CarResponse car = CarResponse.builder().id(1L).brand("Toyota").model("Yaris")
                .matricue("A-1-123").client(new Client(1L, "Amine SAFI", 23)).build();
        when(carService.findAll()).thenReturn(List.of(car));

        mockMvc.perform(get("/api/car"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].brand").value("Toyota"))
                .andExpect(jsonPath("$[0].client.nom").value("Amine SAFI"));
    }

    @Test
    void getById_renvoieLaVoiture() throws Exception {
        when(carService.findById(1L)).thenReturn(CarResponse.builder().id(1L).brand("Dacia").model("Logan").build());

        mockMvc.perform(get("/api/car/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("Logan"));
    }
}
