package org.mag.infra.json.handler;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JacksonStdImpl;
import com.fasterxml.jackson.databind.ser.std.NumberSerializer;

import java.io.IOException;

/**
 * 超出 JS 安全整数范围的数字序列化为字符串（移植 ruoyi-common-json BigNumberSerializer，
 * 契约一致：±9007199254740991 内保持数值，超出输出字符串，防前端精度丢失）。
 *
 * @author mag-v2
 */
@JacksonStdImpl
public class BigNumberSerializer extends NumberSerializer {

    /** 单例（Long.class / Long.TYPE / BigInteger.class 共用） */
    public static final BigNumberSerializer INSTANCE = new BigNumberSerializer(Number.class);

    /** 根据 JS Number.MAX_SAFE_INTEGER 与 Number.MIN_SAFE_INTEGER 得来 */
    private static final long MAX_SAFE_INTEGER = 9007199254740991L;

    /** JavaScript 最小安全整数 */
    private static final long MIN_SAFE_INTEGER = -9007199254740991L;

    public BigNumberSerializer(Class<? extends Number> rawType) {
        super(rawType);
    }

    @Override
    public void serialize(Number value, JsonGenerator gen, SerializerProvider provider) throws IOException {
        // 超出范围 序列化为字符串
        if (value.longValue() >= MIN_SAFE_INTEGER && value.longValue() <= MAX_SAFE_INTEGER) {
            super.serialize(value, gen, provider);
        } else {
            gen.writeString(value.toString());
        }
    }
}
