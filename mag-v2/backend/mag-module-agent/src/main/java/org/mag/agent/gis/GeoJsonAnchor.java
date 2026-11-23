package org.mag.agent.gis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 从 GeoJSON Geometry 取一个可飞行的中心点，以及经纬度范围。
 */
public final class GeoJsonAnchor {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private GeoJsonAnchor() {
    }

    public record Anchor(double lon, double lat, List<Double> bbox) {
    }

    public static Anchor fromGeoJson(String geometry) {
        if (geometry == null || geometry.isBlank()) {
            return null;
        }
        try {
            return fromNode(MAPPER.readTree(geometry));
        } catch (Exception ignored) {
            return null;
        }
    }

    static Anchor fromNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String type = node.path("type").asText("");
        JsonNode coordinates = node.get("coordinates");
        List<double[]> points = new ArrayList<>();
        switch (type) {
            case "Point" -> addPoint(points, coordinates);
            case "LineString", "MultiPoint" -> addPointList(points, coordinates);
            case "Polygon", "MultiLineString" -> {
                if (coordinates != null && coordinates.isArray() && !coordinates.isEmpty()) {
                    addPointList(points, coordinates.get(0));
                }
            }
            case "MultiPolygon" -> {
                if (coordinates != null && coordinates.isArray() && !coordinates.isEmpty()) {
                    JsonNode first = coordinates.get(0);
                    if (first != null && first.isArray() && !first.isEmpty()) {
                        addPointList(points, first.get(0));
                    }
                }
            }
            default -> {
                return null;
            }
        }
        if (points.isEmpty()) {
            return null;
        }
        double minLon = Double.POSITIVE_INFINITY;
        double minLat = Double.POSITIVE_INFINITY;
        double maxLon = Double.NEGATIVE_INFINITY;
        double maxLat = Double.NEGATIVE_INFINITY;
        double sumLon = 0;
        double sumLat = 0;
        for (double[] p : points) {
            sumLon += p[0];
            sumLat += p[1];
            minLon = Math.min(minLon, p[0]);
            minLat = Math.min(minLat, p[1]);
            maxLon = Math.max(maxLon, p[0]);
            maxLat = Math.max(maxLat, p[1]);
        }
        int n = points.size();
        return new Anchor(sumLon / n, sumLat / n, List.of(minLon, minLat, maxLon, maxLat));
    }

    private static void addPointList(List<double[]> into, JsonNode array) {
        if (array == null || !array.isArray()) {
            return;
        }
        for (JsonNode item : array) {
            addPoint(into, item);
        }
    }

    private static void addPoint(List<double[]> into, JsonNode point) {
        if (point == null || !point.isArray() || point.size() < 2 || !point.get(0).isNumber() || !point.get(1).isNumber()) {
            return;
        }
        double lon = point.get(0).asDouble();
        double lat = point.get(1).asDouble();
        if (lon < -180 || lon > 180 || lat < -90 || lat > 90) {
            return;
        }
        into.add(new double[] {lon, lat});
    }
}
