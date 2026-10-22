package org.mag.infra.json.handler;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * 宽松 LocalDateTime 反序列化（移植 ruoyi-common-json CustomLocalDateTimeDeserializer：
 * 空串返回 null，否则按旧系统 Hutool 解析语义多格式尝试）。
 *
 * @author mag-v2
 */
public class CustomLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    @Override
    public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String text = p.getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        LocalDateTime value = LenientDateTimeParser.parseOrNull(text);
        if (value == null) {
            throw JsonMappingException.from(p,
                "Cannot deserialize value of type java.time.LocalDateTime from String \""
                    + text.trim() + "\": expected 'yyyy-MM-dd HH:mm:ss' or ISO-8601 datetime");
        }
        return value;
    }
}
