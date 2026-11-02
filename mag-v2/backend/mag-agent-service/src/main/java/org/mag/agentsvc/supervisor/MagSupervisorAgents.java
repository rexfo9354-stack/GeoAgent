package org.mag.agentsvc.supervisor;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/**
 * Supervisor 路由式多智能体的三个专业子智能体接口定义。
 *
 * 采用 langchain4j-agentic 官方「typed subagent」契约：
 *  - {@code @Agent} 的 description 是 Supervisor 做路由判断的关键依据；
 *  - 输入统一用 {@code @V("task")} 接收 Supervisor 委派的任务文本，配合 {@code @UserMessage} 模板拼装提示词；
 *  - Supervisor 的 planner 会按子智能体方法签名的 {@code @V} 参数名生成匹配的 arguments，实现任务下发。
 *
 * 分工：
 *  - 设备运维   → 设备列表/告警/任务（绑定 PlatformTools）
 *  - 知识检索   → 平台知识库/规范/原理（绑定 KnowledgeTools）
 *  - 空间天气   → Kp 指数/磁暴窗口/NOAA 等级（绑定 SpaceWeatherTools）
 */
public final class MagSupervisorAgents {

    private MagSupervisorAgents() {
    }

    /** 设备运维智能体：设备状态、告警、任务查询 */
    public interface DeviceOpsAgent {

        @SystemMessage("你是地磁平台设备运维专家。只回答设备状态、告警、任务相关问题；所有数字必须来自工具返回，禁止编造。")
        @UserMessage("你被委派了以下任务，请使用可用工具完成并返回最终结论。委派任务：{{task}}")
        @Agent(name = "device-ops", description = "地磁设备运维专家：查询设备在线状态、活动告警、任务列表与详情")
        String handle(@V("task") String task);
    }

    /** 知识检索智能体：平台知识库、地磁探测原理、设备使用说明、操作规范 */
    public interface KnowledgeAgent {

        @SystemMessage("你是地磁平台知识检索专家。回答前必须调用知识检索工具，关键事实标注引用编号，未命中时如实说明。")
        @UserMessage("你被委派了以下任务，请使用可用工具完成并返回最终结论。委派任务：{{task}}")
        @Agent(name = "knowledge", description = "知识检索专家：检索地磁探测原理、设备使用说明、平台操作指南等领域知识")
        String handle(@V("task") String task);
    }

    /** 空间天气智能体：Kp 指数、磁暴窗口、NOAA 等级 */
    public interface SpaceWeatherAgent {

        @SystemMessage("你是空间天气专家。只回答 Kp 指数、磁暴窗口、NOAA 等级相关问题；所有数字必须来自工具返回。")
        @UserMessage("你被委派了以下任务，请使用可用工具完成并返回最终结论。委派任务：{{task}}")
        @Agent(name = "space-weather", description = "空间天气专家：查询 NOAA SWPC 的 Kp 指数、预报与磁暴等级，判断作业窗口")
        String handle(@V("task") String task);
    }
}
