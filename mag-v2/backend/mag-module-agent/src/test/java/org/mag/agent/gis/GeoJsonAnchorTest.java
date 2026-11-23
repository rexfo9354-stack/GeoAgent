package org.mag.agent.gis;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class GeoJsonAnchorTest {

    @Test
    void averagesPolygonRing() {
        GeoJsonAnchor.Anchor anchor = GeoJsonAnchor.fromGeoJson(
            "{\"type\":\"Polygon\",\"coordinates\":[[[120,30],[122,30],[122,32],[120,32],[120,30]]]}");
        assertNotNull(anchor);
        assertEquals(120.8, anchor.lon(), 0.001);
        assertEquals(30.8, anchor.lat(), 0.001);
        assertEquals(120.0, anchor.bbox().get(0));
        assertEquals(32.0, anchor.bbox().get(3));
    }

    @Test
    void rejectsBlankGeometry() {
        assertNull(GeoJsonAnchor.fromGeoJson(" "));
    }
}
