package com.ether.radar;

import com.ether.radar.core.OperatorNames;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class OperatorNamesTest {

    @Test
    public void knownMccMncWinsOverGarbageName() {
        assertEquals("МТС", OperatorNames.resolve("25001", "puki", "MTS RUS"));
        assertEquals("МегаФон", OperatorNames.resolve("25002", "puki", "MegaFon"));
        assertEquals("Tele2", OperatorNames.resolve("25020", "puki", "Tele2"));
        assertEquals("Билайн", OperatorNames.resolve("25099", "puki", "Beeline"));
    }

    @Test
    public void unknownCodeFallsBackToSimOrDash() {
        assertEquals("Мой Оператор", OperatorNames.resolve("99999", "puki", "Мой Оператор"));
        assertEquals("—", OperatorNames.resolve("", "puki", ""));
    }
}
