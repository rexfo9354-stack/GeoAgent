package org.mag.infra.json.config;

import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.mag.infra.json.handler.BigNumberSerializer;
import org.mag.infra.json.handler.CustomDateDeserializer;
import org.mag.infra.json.handler.CustomLocalDateTimeDeserializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.TimeZone;

/**
 * Jackson 全局序列化契约（移植 ruoyi-common-json JacksonConfig，Jackson 2 等价实现）：
 *
 * <ul>
 *   <li>Long/BigInteger 超出 JS 安全整数（±9007199254740991）序列化为字符串，范围内保持数值</li>
 *   <li>BigDecimal 序列化为字符串（ToStringSerializer）</li>
 *   <li>LocalDateTime 序列化为 {@code yyyy-MM-dd HH:mm:ss}（旧系统响应格式，黄金 diff 按值比对）</li>
 *   <li>LocalDateTime/Date 反序列化宽松解析（兼容旧格式与 ISO-8601）</li>
 *   <li>默认时区 = 系统时区（旧 JsonMapperBuilderCustomizer.defaultTimeZone）</li>
 * </ul>
 *
 * <p>以 SimpleModule Bean 注册，Spring Boot 自动装配进全局 ObjectMapper；
 * 单模块注册顺序在 JavaTimeModule 之后，LocalDateTime 自定义序列化生效。</p>
 *
 * @author mag-v2
 */
@Configuration
public class MagJacksonConfig {

    @Bean
    public SimpleModule magJacksonModule() {
        SimpleModule module = new SimpleModule();
        module.addSerializer(Long.class, BigNumberSerializer.INSTANCE);
        module.addSerializer(Long.TYPE, BigNumberSerializer.INSTANCE);
        module.addSerializer(BigInteger.class, BigNumberSerializer.INSTANCE);
        module.addSerializer(BigDecimal.class, ToStringSerializer.instance);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
        module.addDeserializer(LocalDateTime.class, new CustomLocalDateTimeDeserializer());
        module.addDeserializer(Date.class, new CustomDateDeserializer());
        return module;
    }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer magJacksonCustomizer() {
        return builder -> builder.timeZone(TimeZone.getDefault());
    }
}
