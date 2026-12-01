package com.example.client.controllers;

import com.example.client.entities.Client;
import com.example.client.services.ClientService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Tests de la couche web : endpoints /api/client testes avec MockMvc (sans demarrer de serveur). */
@ExtendWith(MockitoExtension.class)
class ClientControllerTest {

    @Mock
    private ClientService service;

    @InjectMocks
    private ClientController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void getAll_renvoieLaListeEnJson() throws Exception {
        when(service.findAll()).thenReturn(List.of(new Client(1L, "Amine SAFI", 23f)));

        mockMvc.perform(get("/api/client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nom").value("Amine SAFI"))
                .andExpect(jsonPath("$[0].age").value(23.0));
    }

    @Test
    void getById_renvoieLeClient() throws Exception {
        when(service.findById(2L)).thenReturn(new Client(2L, "Amal ALAOUI", 22f));

        mockMvc.perform(get("/api/client/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.nom").value("Amal ALAOUI"));
    }

    @Test
    void post_ajouteUnClient() throws Exception {
        mockMvc.perform(post("/api/client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\":\"Karim\",\"age\":25}"))
                .andExpect(status().isOk());

        ArgumentCaptor<Client> captor = ArgumentCaptor.forClass(Client.class);
        verify(service).addClient(captor.capture());
        assertEquals("Karim", captor.getValue().getNom());
        assertEquals(25f, captor.getValue().getAge());
    }
}
