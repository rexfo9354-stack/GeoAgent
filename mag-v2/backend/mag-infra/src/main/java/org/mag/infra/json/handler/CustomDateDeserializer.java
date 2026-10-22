package org.mag.infra.json.handler;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * 宽松 java.util.Date 反序列化（移植 ruoyi-common-json CustomDateDeserializer：
 * 空串返回 null，否则按 Hutool 解析语义转换，系统时区）。
 *
 * @author mag-v2
 */
public class CustomDateDeserializer extends JsonDeserializer<Date> {

    @Override
    public Date deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String text = p.getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        LocalDateTime value = LenientDateTimeParser.parseOrNull(text);
        if (value == null) {
            throw JsonMappingException.from(p,
                "Cannot deserialize value of type java.util.Date from String \""
                    + text.trim() + "\": expected 'yyyy-MM-dd HH:mm:ss' or ISO-8601 datetime");
        }
        return Date.from(value.atZone(ZoneId.systemDefault()).toInstant());
    }
}
