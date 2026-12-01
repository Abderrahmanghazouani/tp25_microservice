package com.example.client.services;

import com.example.client.entities.Client;
import com.example.client.repositories.ClientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Tests unitaires du service client : le repository JPA est simule (ni MySQL ni Consul requis). */
@ExtendWith(MockitoExtension.class)
class ClientServiceTest {

    @Mock
    private ClientRepository clientRepository;

    @InjectMocks
    private ClientService clientService;

    @Test
    void findAll_retourneTousLesClients() {
        when(clientRepository.findAll()).thenReturn(List.of(
                new Client(1L, "Amine SAFI", 23f), new Client(2L, "Amal ALAOUI", 22f)));

        List<Client> clients = clientService.findAll();

        assertEquals(2, clients.size());
        assertEquals("Amine SAFI", clients.get(0).getNom());
        verify(clientRepository).findAll();
    }

    @Test
    void findById_clientExistant() throws Exception {
        when(clientRepository.findById(1L)).thenReturn(Optional.of(new Client(1L, "Amine SAFI", 23f)));

        Client client = clientService.findById(1L);

        assertEquals("Amine SAFI", client.getNom());
        assertEquals(23f, client.getAge());
    }

    @Test
    void findById_clientInexistant_leveUneException() {
        when(clientRepository.findById(99L)).thenReturn(Optional.empty());

        Exception ex = assertThrows(Exception.class, () -> clientService.findById(99L));
        assertEquals("Invalid Client ID", ex.getMessage());
    }

    @Test
    void addClient_enregistreLeClient() {
        Client nouveau = new Client(null, "Samir RAMI", 22f);

        clientService.addClient(nouveau);

        verify(clientRepository, times(1)).save(nouveau);
    }
}
