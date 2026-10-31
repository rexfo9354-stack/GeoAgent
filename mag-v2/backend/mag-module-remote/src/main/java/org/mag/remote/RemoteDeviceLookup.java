package org.mag.remote;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.device.api.DeviceLookup;
import org.mag.device.api.DeviceRef;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class RemoteDeviceLookup implements DeviceLookup {

    private final DomainReadClient reads;

    @Override
    public Optional<DeviceRef> findBySn(String sn) {
        return Optional.ofNullable(ref(reads.one("device", "findBySn", Map.of("sn", sn == null ? "" : sn))));
    }

    @Override
    public Optional<DeviceRef> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(ref(reads.one("device", "findById", Map.of("id", id))));
    }

    @Override
    public List<DeviceRef> findBySns(List<String> sns) {
        List<DeviceRef> out = new ArrayList<>();
        for (JsonNode node : reads.list("device", "findBySns", Map.of("sns", sns == null ? List.of() : sns))) {
            DeviceRef item = ref(node);
            if (item != null) {
                out.add(item);
            }
        }
        return out;
    }

    private static DeviceRef ref(JsonNode node) {
        if (node == null || node.isNull() || !node.isObject()) {
            return null;
        }
        return new DeviceRef(
            node.path("id").isNumber() ? node.path("id").asLong() : null,
            text(node, "sn"),
            text(node, "model"),
            node.path("tenantId").isNumber() ? node.path("tenantId").asLong() : null,
            node.path("deptId").isNumber() ? node.path("deptId").asLong() : null,
            text(node, "status"));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
