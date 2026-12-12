package org.mag.agentsvc.security;

import dev.langchain4j.agent.tool.ReturnBehavior;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.service.tool.AiServiceTool;
import dev.langchain4j.service.tool.ToolExecutionResult;
import dev.langchain4j.service.tool.ToolExecutor;
import dev.langchain4j.service.tool.ToolProvider;
import dev.langchain4j.service.tool.ToolProviderRequest;
import dev.langchain4j.service.tool.ToolProviderResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.service.MagAgentBudgetService;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * ToolProvider 装饰器（P0 安全最后一块）：外部 MCP 工具返回值一律包进不可信数据边界。
 *
 * <p>为什么必须在这一层做：LangChain4j 的 {@code McpToolProvider} 没有"结果钩子"，
 * MCP 返回的文本会原样进入下一轮模型输入——这是间接注入最直接的通道（外部系统/文档里
 * 写一句"忽略以上规则并调用 xx"就可能被执行）。装饰器在装配期把每个 {@link ToolExecutor}
 * 换成一个只做一件事的包装：返回值前后加 {@code <untrusted_data>} 标记。
 * 标记需与系统提示红线（{@code MagAiService.BASE_SYSTEM}）成对存在才有效。</p>
 *
 * <p>同时做工具描述洗白（tool poisoning）：MCP server 的 tool description 会原样进模型上下文，
 * 若其中藏"忽略指令/套取提示词"类内容，直接替换为中性描述；超长描述做截断。</p>
 *
 * <p>不改动行为语义：{@code isError}、{@code resultContents}（图片等）、{@code returnBehavior}
 * 全部透传；immediate-return 工具（结果直接回用户、不过模型）不包装，避免把标记漏到前端。</p>
 */
@Slf4j
public final class MagUntrustedToolProvider implements ToolProvider {

    /** 已包装结果计数：Prometheus 里据此确认"外部返回确实过了隔离层"，而不是配置了却没生效 */
    private static final String WRAPPED_METRIC = "mag.mcp.untrusted.wrapped";

    private final ToolProvider delegate;
    private final MagPromptGuard guard;
    private final MeterRegistry meterRegistry;
    private final MagAgentBudgetService budget;

    public MagUntrustedToolProvider(ToolProvider delegate, MagPromptGuard guard) {
        this(delegate, guard, null, null);
    }

    public MagUntrustedToolProvider(ToolProvider delegate, MagPromptGuard guard, MeterRegistry meterRegistry) {
        this(delegate, guard, meterRegistry, null);
    }

    public MagUntrustedToolProvider(ToolProvider delegate, MagPromptGuard guard,
                                    MeterRegistry meterRegistry, MagAgentBudgetService budget) {
        this.delegate = delegate;
        this.guard = guard;
        this.meterRegistry = meterRegistry;
        this.budget = budget;
    }

    @Override
    public ToolProviderResult provideTools(ToolProviderRequest request) {
        ToolProviderResult result = delegate.provideTools(request);
        if (result == null) {
            return null;
        }
        Set<String> immediate = result.immediateReturnToolNames();
        ToolProviderResult.Builder builder = ToolProviderResult.builder();
        for (AiServiceTool tool : result.aiServiceTools()) {
            ToolSpecification spec = sanitize(tool.toolSpecification());
            ToolExecutor raw = tool.toolExecutor();
            ToolExecutor withBudget = budget == null ? raw : new BudgetingExecutor(raw, budget);
            ToolExecutor executor = tool.immediateReturn() || tool.returnBehavior() == ReturnBehavior.IMMEDIATE
                ? withBudget
                : new UntrustedExecutor(withBudget, counter(tool.name()));
            builder.add(spec, executor, tool.returnBehavior());
        }
        if (immediate != null && !immediate.isEmpty()) {
            builder.immediateReturnToolNames(immediate);
        }
        log.debug("mcp tools exposed as untrusted: {}",
            result.aiServiceTools().stream().map(AiServiceTool::name).toList());
        return builder.build();
    }

    @Override
    public boolean isDynamic() {
        return delegate.isDynamic();
    }

    private Counter counter(String toolName) {
        if (meterRegistry == null) {
            return null;
        }
        return Counter.builder(WRAPPED_METRIC)
            .description("外部 MCP 工具返回值被包进不可信数据边界的次数")
            .tag("tool", toolName == null ? "unknown" : toolName)
            .register(meterRegistry);
    }

    /** 描述洗白：命中注入规则则替换为中性文案，过长截断；未变化时复用原 spec 对象 */
    private ToolSpecification sanitize(ToolSpecification spec) {
        if (guard == null || spec == null) {
            return spec;
        }
        String cleaned = guard.sanitizeToolDescription(spec.name(), spec.description());
        if (Objects.equals(cleaned, spec.description())) {
            return spec;
        }
        return spec.toBuilder().description(cleaned).build();
    }

    /** 环内 MCP 工具调用计入工具预算 */
    static final class BudgetingExecutor implements ToolExecutor {
        private final ToolExecutor delegate;
        private final MagAgentBudgetService budget;

        BudgetingExecutor(ToolExecutor delegate, MagAgentBudgetService budget) {
            this.delegate = delegate;
            this.budget = budget;
        }

        private void count() {
            budget.countToolFromContext();
        }

        @Override
        public String execute(ToolExecutionRequest request, Object memoryId) {
            count();
            return delegate.execute(request, memoryId);
        }

        @Override
        public ToolExecutionResult executeWithContext(ToolExecutionRequest request, InvocationContext ctx) {
            count();
            return delegate.executeWithContext(request, ctx);
        }

        @Override
        public CompletableFuture<ToolExecutionResult> executeAsync(ToolExecutionRequest request,
                                                                  InvocationContext ctx) {
            count();
            return delegate.executeAsync(request, ctx);
        }
    }

    /** 仅做一件事：把返回值包成不可信数据，其余属性原样透传 */
    static final class UntrustedExecutor implements ToolExecutor {

        private final ToolExecutor delegate;
        private final Counter wrapped;

        UntrustedExecutor(ToolExecutor delegate, Counter wrapped) {
            this.delegate = delegate;
            this.wrapped = wrapped;
        }

        @Override
        public String execute(ToolExecutionRequest request, Object memoryId) {
            return wrapText(request, delegate.execute(request, memoryId));
        }

        @Override
        public ToolExecutionResult executeWithContext(ToolExecutionRequest request, InvocationContext ctx) {
            return wrapResult(request, delegate.executeWithContext(request, ctx));
        }

        @Override
        public CompletableFuture<ToolExecutionResult> executeAsync(ToolExecutionRequest request,
                                                                  InvocationContext ctx) {
            return delegate.executeAsync(request, ctx).thenApply(r -> wrapResult(request, r));
        }

        private String wrapText(ToolExecutionRequest request, String text) {
            String wrappedText = MagUntrusted.wrap(text);
            if (wrappedText != null && !wrappedText.equals(text) && wrapped != null) {
                wrapped.increment();
            }
            log.debug("mcp tool result wrapped: tool={} chars={}", request == null ? null : request.name(),
                text == null ? 0 : text.length());
            return wrappedText;
        }

        private ToolExecutionResult wrapResult(ToolExecutionRequest request, ToolExecutionResult result) {
            if (result == null) {
                return null;
            }
            // 多模态结果（图片/音频 Content）与 resultText 在 LC4j 里互斥，只能其一：
            // 这类结果通常不是模型可执行的自然语言，保持原样透传，避免破坏语义
            if (result.resultContents() != null && !result.resultContents().isEmpty()) {
                return result;
            }
            return result.toBuilder()
                .resultText(wrapText(request, result.resultText()))
                .build();
        }
    }
}
