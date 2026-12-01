package com.graphhopper.converter.resources;

import jakarta.ws.rs.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AbstractConverterResourceTest {

    @Test
    public void testParsePoint() {
        assertArrayEquals(new String[]{"52.5", "13.4"}, AbstractConverterResource.parsePoint("52.5,13.4"));
        assertArrayEquals(new String[]{"52.5", "13.4"}, AbstractConverterResource.parsePoint(" 52.5 , 13.4 "));
        // lat and lon only if both are specified
        for (String p : new String[]{"", " ", "52.5", "52.5,", "52.5, ", ",13.4", ","})
            assertNull(AbstractConverterResource.parsePoint(p), p);

        for (String p : new String[]{"1,2,3", "a,13.4", "NaN,NaN", "91,0", "0,181"})
            assertThrows(BadRequestException.class, () -> AbstractConverterResource.parsePoint(p), p);
    }

    @Test
    public void testReverseNeedsLatAndLon() {
        AbstractConverterResource r = new AbstractConverterResource() {
        };
        assertThrows(BadRequestException.class, () -> r.checkInvalidParameter(true, "", "52.5,"));
        assertNull(r.checkInvalidParameter(false, "berlin", "52.5,"));
        assertArrayEquals(new String[]{"52.5", "13.4"}, r.checkInvalidParameter(true, "", "52.5,13.4"));
    }
}
