package org.mag.system.api;

import org.mag.system.api.domain.PushPayloadDTO;

import java.util.List;

/**
 * 通用 消息服务（契约不变）
 *
 * @author Lion Li
 */
public interface MessageService {

    /**
     * 发送指定用户文本消息
     */
    void sendMessage(Long userId, String message);

    /**
     * 全局广播文本消息
     */
    void sendMessage(String message);

    /**
     * 发送指定用户自定义消息体
     */
    void sendMessage(Long userId, PushPayloadDTO payload);

    /**
     * 全局广播自定义消息体
     */
    void sendMessage(PushPayloadDTO payload);

    /**
     * 批量发布消息给指定用户列表
     */
    void publishMessage(List<Long> userIds, PushPayloadDTO payload);

    /**
     * 发布全局广播文本消息
     */
    void publishAll(String message);

    /**
     * 发布全局广播自定义消息体
     */
    void publishAll(PushPayloadDTO payload);

}
