
package com.medicalsystem.hospital;

import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HospitalControllerTest {
    @Test
    void shouldCreateHospital() throws Exception {
        HospitalService hospitalService = mock(HospitalService.class);

        HospitalRequest request = new HospitalRequest(
                "Szpital Wojewódzki",
                "ul. Zdrowia 15"
        );

        HospitalResponse response = new HospitalResponse(
                4L,
                "Szpital Wojewódzki",
                "ul. Zdrowia 15"
        );

        when(hospitalService.createHospital(any(HospitalRequest.class)))
                .thenReturn(response);

        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new HospitalController(hospitalService))
                .build();

        mockMvc.perform(post("/api/hospitals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {
                          "name": "Szpital Wojewódzki",
                          "address": "ul. Zdrowia 15"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Szpital Wojewódzki"))
                .andExpect(jsonPath("$.address").value("ul. Zdrowia 15"));

        verify(hospitalService).createHospital(any(HospitalRequest.class));
    }
    @Test
    void shouldReturnHospitalsAsJson() throws Exception {

        // 1. Tworzymy fikcyjny serwis
        HospitalService hospitalService = mock(HospitalService.class);

        // 2. Ustalamy, co ma zwrócić serwis
        when(hospitalService.getAllHospitals())
                .thenReturn(List.of(
                        new HospitalResponse(
                                1L,
                                "Szpital Testowy",
                                "ul. Testowa 1"
                        )
                ));

        // 3. Przygotowujemy kontroler do testowania
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new HospitalController(hospitalService)
                )
                .build();

        // 4. Symulujemy żądanie GET i sprawdzamy odpowiedź
        mockMvc.perform(get("/api/hospitals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name")
                        .value("Szpital Testowy"))
                .andExpect(jsonPath("$[0].address")
                        .value("ul. Testowa 1"));

        // 5. Sprawdzamy, czy kontroler wywołał serwis
        verify(hospitalService).getAllHospitals();
    }

}
