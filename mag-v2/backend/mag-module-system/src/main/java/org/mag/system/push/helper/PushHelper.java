package org.mag.system.push.helper;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.framework.core.enums.PushSourceEnum;
import org.mag.framework.core.enums.PushTypeEnum;
import org.mag.system.api.domain.PushPayloadDTO;

import java.util.List;

/**
 * 统一消息推送工具（mag 精简实现）。
 * <p>
 * 旧系统经 WebSocket/SSE 向在线终端实时推送；mag-v2 首期不引入
 * push 通道（websocket/sse），消息落库能力保留（见 SysMessageServiceImpl），
 * 实时推送在此空转并记录 debug 日志。后续接入推送通道时替换本类实现即可，
 * 调用方契约不变。
 *
 * @author mag-v2
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class PushHelper {

    /**
     * 消息推送开关，读取配置 message.enabled，默认关闭。
     */
    public static boolean isEnabled() {
        return false;
    }

    /**
     * 发送指定用户文本消息
     */
    public static void sendMessage(Long userId, String message) {
        sendMessage(userId, buildMessage(message));
    }

    /**
     * 全局广播文本消息
     */
    public static void sendMessage(String message) {
        sendMessage(buildMessage(message));
    }

    /**
     * 发送指定用户自定义消息体
     */
    public static void sendMessage(Long userId, PushPayloadDTO payload) {
        log.debug("[push] sendMessage userId={}, payload={}", userId, payload);
    }

    /**
     * 全局广播自定义消息体
     */
    public static void sendMessage(PushPayloadDTO payload) {
        log.debug("[push] broadcast payload={}", payload);
    }

    /**
     * 批量发布消息给指定用户列表
     */
    public static void publishMessage(List<Long> userIds, PushPayloadDTO payload) {
        log.debug("[push] publishMessage userIds={}, payload={}", userIds, payload);
    }

    /**
     * 发布全局广播文本消息
     */
    public static void publishAll(String message) {
        publishAll(buildMessage(message));
    }

    /**
     * 发布全局广播自定义消息体
     */
    public static void publishAll(PushPayloadDTO payload) {
        log.debug("[push] publishAll payload={}", payload);
    }

    /**
     * 构建默认格式的消息推送体
     */
    private static PushPayloadDTO buildMessage(String message) {
        return PushPayloadDTO.of(PushTypeEnum.MESSAGE, PushSourceEnum.BACKEND, message, null);
    }

}
