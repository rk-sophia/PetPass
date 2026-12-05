package com.petpass.tutor.models;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;

public class PetTest {
    @Test public void newPetDocumentContainsOnlyPetAndCheckInFields() {
        Pet pet = new Pet("pet-1", "Tico", "Cachorro", "SRD", "Médio", "3");
        assertEquals(Map.of("petId", "pet-1", "nome", "Tico", "especie", "Cachorro",
                "raca", "SRD", "porte", "Médio", "idade", "3", "checkinsRealizados", 0),
                pet.dadosCadastro());
    }
}
