package org.mag.agentsvc.retry;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;

import java.util.List;

/**
 * ChatModel 装饰器：对瞬态 LLM/网关失败做退避重试（计入同一次 Agent 工具环，不另计预算）。
 */
public final class RetryingChatModel implements ChatModel {

    private final ChatModel delegate;
    private final MagRetryExecutor retry;

    public RetryingChatModel(ChatModel delegate, MagRetryExecutor retry) {
        this.delegate = delegate;
        this.retry = retry;
    }

    @Override
    public ChatResponse chat(List<ChatMessage> messages) {
        return retry.call(MagRetryExecutor.Kind.LLM, "chatModel.chat(list)",
            () -> delegate.chat(messages));
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
        return retry.call(MagRetryExecutor.Kind.LLM, "chatModel.chat(request)",
            () -> delegate.chat(request));
    }

    /** 供应用热切 Provider：若底层是 GatewayChatModel 可继续 withRouting */
    public ChatModel delegate() {
        return delegate;
    }
}
