<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import {
  agentChatStream,
  agentMultiRun,
  agentRecentRuns,
  agentRunDetail,
  type AgentChatHistoryTurn,
  type AgentChatResult,
  type AgentMultiResult,
  type AgentRunRow
} from '@/api/mag/agent';
import { appList, type AgentApp } from '@/api/mag/model';
import { useAgentLineage, parseAppToolRefs } from '@/composables/useAgentLineage';

type Bubble = {
  role: 'user' | 'assistant' | 'system';
  content: string;
  source?: string;
  meta?: string;
};

const route = useRoute();
const lineage = useAgentLineage();

const input = ref('当前有哪些设备和近期任务？');
const loading = ref(false);
const bubbles = ref<Bubble[]>([
  {
    role: 'system',
    content:
      'LangChain4j AiServices：同一段对话由服务端记忆续写。可问设备、任务、地磁知识；需要数据时由助手调用工具。'
  }
]);
const history = ref<AgentChatHistoryTurn[]>([]);
const conversationId = ref(newConversationId());
const last = ref<AgentChatResult | null>(null);
const recent = ref<AgentRunRow[]>([]);
const listEl = ref<HTMLElement | null>(null);

const apps = ref<AgentApp[]>([]);
const boundAppKey = ref<string>('');

// 阶段7：编排模式切换 —— single=AiServices 单智能体；multi=Supervisor 路由式多智能体
const orchestrationMode = ref<'single' | 'multi'>('single');
const multiResult = ref<AgentMultiResult | null>(null);

const boundApp = computed(() => apps.value.find((a) => a.appKey === boundAppKey.value) ?? null);
const assembly = computed(() => {
  const app = boundApp.value;
  if (!app) return null;
  const refs = parseAppToolRefs(app.tools);
  return {
    promptCode: app.promptCode || 'default',
    knowledge: app.knowledge || refs.knowledge,
    platform: refs.platform,
    mcpAll: refs.mcpAll,
    mcpTools: refs.mcpTools,
    status: app.status
  };
});

async function loadApps() {
  try {
    const r = await appList();
    apps.value = (r.data || []).filter((a) => a.status === 'ACTIVE');
  } catch {
    apps.value = [];
  }
}

async function loadRecent() {
  try {
    const res = await agentRecentRuns(15);
    recent.value = res.data ?? [];
  } catch {
    /* ignore */
  }
}

async function scrollBottom() {
  await nextTick();
  if (listEl.value) {
    listEl.value.scrollTop = listEl.value.scrollHeight;
  }
}

function newConversationId() {
  const rnd = globalThis.crypto?.randomUUID?.() ?? Math.random().toString(16).slice(2);
  return `web-${rnd}`;
}

async function send() {
  const q = input.value.trim();
  if (!q) {
    ElMessage.warning('请输入问题');
    return;
  }
  if (orchestrationMode.value === 'multi') {
    await sendMulti(q);
    return;
  }
  const prior = history.value.slice(-8);
  bubbles.value.push({ role: 'user', content: q });
  bubbles.value.push({
    role: 'assistant',
    content: '',
    meta: boundApp.value ? `LangChain4j · ${boundApp.value.appKey}` : 'LangChain4j'
  });
  const aiIndex = bubbles.value.length - 1;
  loading.value = true;
  input.value = '';
  await scrollBottom();
  let failed = false;
  try {
    await agentChatStream(q, (name, data) => {
      const ai = bubbles.value[aiIndex];
      if (!ai) return;
      if (name === 'delta') {
        ai.content += String(data?.text ?? '');
        void scrollBottom();
      } else if (name === 'replace') {
        // 引用校验未通过：已下发的 token 无法撤回，用整段安全文本覆盖气泡
        ai.content = String(data?.text ?? '');
        ai.meta = '引用校验 · 已拦截';
        void scrollBottom();
      } else if (name === 'result') {
        last.value = data as AgentChatResult;
        if ((data as AgentChatResult)?.status === 'CITATION_BLOCKED') {
          ai.meta = '引用校验 · 已拦截';
        }
        const faith = (data as AgentChatResult)?.faithfulness;
        if (faith && faith.verdict === 'LOW_FAITHFULNESS') {
          // 只做标注，不撤内容：拦截是 citation guard 的事，这里是"内容可能没被原文支持"的提示
          const rate = (Number(faith.supportRate) * 100).toFixed(0);
          ai.meta = `忠实度 ${rate}% · 有未支撑断言`;
        }
        const snippet = (data as AgentChatResult)?.dify?.snippet;
        if (snippet && (data as AgentChatResult)?.dify?.status === 'OK') {
          bubbles.value.splice(aiIndex, 0, {
            role: 'assistant',
            content: snippet,
            source: 'knowledge',
            meta: 'Dify'
          });
          bubbles.value[aiIndex + 1].meta = boundApp.value
            ? `LangChain4j · ${boundApp.value.appKey}`
            : 'LangChain4j';
        }
        if (!ai.content) {
          ai.content = String((data as AgentChatResult)?.answer ?? '');
        }
      } else if (name === 'error') {
        failed = true;
        ai.content = `错误：${data?.message ?? '提问失败'}`;
        ai.meta = undefined;
      }
    }, undefined, {
      history: prior,
      conversationId: conversationId.value,
      appKey: boundAppKey.value || undefined
    });
    if (!failed) {
      const ai = bubbles.value.find((b, i) => i >= aiIndex && b.role === 'assistant' && b.source !== 'knowledge')
        ?? bubbles.value[aiIndex];
      const answer = (ai?.content || last.value?.answer || '').trim();
      if (answer) {
        const snippet = last.value?.dify?.status === 'OK' ? (last.value.dify.snippet || '').trim() : '';
        const stored = (snippet ? `${snippet}\n${answer}` : answer).slice(0, 1000);
        if (last.value?.runId) conversationId.value = last.value.runId;
        history.value.push({ role: 'user', content: q });
        history.value.push({ role: 'assistant', content: stored });
      }
    }
    await loadRecent();
  } catch (e) {
    const msg = e instanceof Error ? e.message : '提问失败';
    bubbles.value.push({ role: 'system', content: `错误：${msg}` });
    ElMessage.error(msg);
  } finally {
    loading.value = false;
    await scrollBottom();
  }
}

/** 阶段7：Supervisor 路由式多智能体提问（同步长调用） */
async function sendMulti(q: string) {
  bubbles.value.push({ role: 'user', content: q });
  bubbles.value.push({ role: 'assistant', content: '', meta: '多智能体 · Supervisor' });
  const aiIndex = bubbles.value.length - 1;
  loading.value = true;
  input.value = '';
  multiResult.value = null;
  await scrollBottom();
  try {
    const res = await agentMultiRun(q);
    const data = res.data;
    const ai = bubbles.value[aiIndex];
    if (ai) {
      ai.content = data?.answer ?? '';
      if (data?.degraded) {
        ai.meta = '多智能体 · Supervisor · 降级';
      }
    }
    multiResult.value = data ?? null;
  } catch (e) {
    const msg = e instanceof Error ? e.message : '多智能体调用失败';
    const ai = bubbles.value[aiIndex];
    if (ai) {
      ai.content = `错误：${msg}`;
      ai.meta = undefined;
    }
    ElMessage.error(msg);
  } finally {
    loading.value = false;
    await scrollBottom();
  }
}

function resetChat() {
  history.value = [];
  last.value = null;
  multiResult.value = null;
  conversationId.value = newConversationId();
  bubbles.value = [
    {
      role: 'system',
      content:
        'LangChain4j AiServices：同一段对话由服务端记忆续写。可问设备、任务、地磁知识；需要数据时由助手调用工具。'
    }
  ];
}

/** Stage D：run 回放抽屉 */
type ToolCallReplay = {
  seqNo?: number;
  toolName?: string;
  argsJson?: string;
  resultJson?: string;
  ok?: boolean;
  errorMsg?: string;
  durationMs?: number;
};
const replayVisible = ref(false);
const replayLoading = ref(false);
const replay = ref<{ run?: AgentRunRow; toolCalls?: ToolCallReplay[] } | null>(null);

async function openReplay(runId?: string) {
  if (!runId) return;
  replayVisible.value = true;
  replayLoading.value = true;
  replay.value = null;
  try {
    const r = await agentRunDetail(runId);
    const data = r.data;
    if (!data) {
      replay.value = null;
      return;
    }
    replay.value = {
      run: data.run,
      toolCalls: (data.toolCalls || []) as ToolCallReplay[]
    };
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载 run 失败');
  } finally {
    replayLoading.value = false;
  }
}

onMounted(async () => {
  await Promise.all([loadRecent(), loadApps()]);
  const ak = typeof route.query.appKey === 'string' ? route.query.appKey : '';
  if (ak) boundAppKey.value = ak;
  const runId = typeof route.query.runId === 'string' ? route.query.runId : '';
  if (runId) void openReplay(runId);
});
</script>

<template>
  <div class="page">
    <PageHead
      title="智航对话"
      subtitle="地磁智航 · LangChain4j AiServices · 服务端会话记忆 · 工具由助手调用"
    >
      <template #actions>
        <el-radio-group v-model="orchestrationMode" size="small">
          <el-radio-button value="single">单智能体</el-radio-button>
          <el-radio-button value="multi">多智能体 Supervisor</el-radio-button>
        </el-radio-group>
        <el-select
          v-if="orchestrationMode === 'single'"
          v-model="boundAppKey"
          clearable
          placeholder="绑定应用（装配摘要）"
          style="width: 220px"
          size="small"
        >
          <el-option
            v-for="a in apps"
            :key="a.appKey"
            :label="`${a.name}（${a.appKey}）`"
            :value="a.appKey"
          />
        </el-select>
        <el-button
          v-if="boundAppKey"
          size="small"
          @click="lineage.toApp({ appKey: boundAppKey })"
        >打开应用</el-button>
      </template>
    </PageHead>

    <el-alert
      v-if="assembly"
      type="info"
      :closable="false"
      show-icon
      class="assembly"
      :title="`装配摘要 · ${boundApp?.name}`"
      :description="`Prompt ${assembly.promptCode} · 平台工具 ${assembly.platform.length} · MCP ${assembly.mcpAll ? '全部' : assembly.mcpTools.length} · 知识库${assembly.knowledge ? '开' : '关'} · ${assembly.status}`"
    />

    <div class="layout">
      <section class="chat">
        <div ref="listEl" class="bubbles">
          <div
            v-for="(b, i) in bubbles"
            :key="i"
            class="row"
            :class="b.role"
          >
            <div class="bubble">
              <div v-if="b.meta" class="tag">{{ b.meta }}</div>
              <pre>{{ b.content }}</pre>
            </div>
          </div>
        </div>
        <div class="composer">
          <el-input
            v-model="input"
            type="textarea"
            :rows="3"
            maxlength="1800"
            show-word-limit
            :placeholder="orchestrationMode === 'multi' ? '多智能体：问设备/任务/告警、地磁知识、空间天气，Supervisor 自动路由到专业智能体' : '输入问题，例如：列出设备和近期任务'"
            @keydown.ctrl.enter="send"
          />
          <el-button type="primary" :loading="loading" @click="send">发送</el-button>
          <el-button :disabled="loading" @click="resetChat">新对话</el-button>
        </div>
      </section>

      <aside class="side">
        <h3>血缘</h3>
        <div class="links">
          <el-button link type="primary" @click="lineage.toApp()">应用管理</el-button>
          <el-button
            v-if="assembly"
            link
            type="primary"
            @click="lineage.toPrompt({ code: assembly.promptCode !== 'default' ? assembly.promptCode : undefined })"
          >Prompt</el-button>
          <el-button link type="primary" @click="lineage.toProvider()">模型 Provider</el-button>
          <el-button link type="primary" @click="lineage.toMcp()">MCP 工具</el-button>
          <el-button v-if="assembly?.knowledge" link type="primary" @click="lineage.toKnowledge()">知识库</el-button>
        </div>

        <h3>多智能体路由</h3>
        <template v-if="multiResult">
          <dl class="meta">
            <dt>模式</dt>
            <dd>{{ multiResult.mode }} {{ multiResult.degraded ? '· 降级' : '' }}</dd>
            <dt>路由到</dt>
            <dd>
              <el-tag
                v-for="a in multiResult.routedAgents || []"
                :key="a"
                size="small"
                effect="light"
                class="route-tag"
              >{{ a }}</el-tag>
              <span v-if="!multiResult.routedAgents?.length" class="hint">—</span>
            </dd>
            <dt>耗时</dt>
            <dd>{{ multiResult.elapsedMs ?? '—' }}ms</dd>
          </dl>
          <template v-if="multiResult.trace?.length">
            <h4>调度 Trace</h4>
            <div v-for="(t, i) in multiResult.trace" :key="i" class="tc-card">
              <div class="tc-head">
                <el-tag size="small" effect="plain">{{ t.agent }}</el-tag>
                <span>{{ t.ms }}ms</span>
              </div>
            </div>
          </template>
          <div v-if="multiResult.error" class="tc-err">错误：{{ multiResult.error }}</div>
        </template>
        <p v-else class="hint">多智能体模式下发送后显示 Supervisor 路由结果</p>

        <h3>本次运行</h3>
        <template v-if="last">
          <dl class="meta">
            <dt>runId</dt>
            <dd>
              <el-button link type="primary" @click="openReplay(last.runId)">{{ last.runId }}</el-button>
            </dd>
            <dt>规划</dt>
            <dd>{{ last.planner }} · {{ last.durationMs }}ms</dd>
            <dt>意图</dt>
            <dd>
              {{ last.intent?.intent || '—' }}
              <template v-if="last.intent?.confidence != null">
                · {{ Number(last.intent.confidence).toFixed(2) }}
              </template>
            </dd>
            <dt>Dify</dt>
            <dd>{{ last.dify?.status }} — {{ last.dify?.note || '—' }}</dd>
          </dl>
          <h4>意图 JSON</h4>
          <pre class="json">{{ JSON.stringify(last.intent ?? last.plan?.intent ?? {}, null, 2) }}</pre>
          <h4>工具观察</h4>
          <pre class="json">{{ JSON.stringify(last.observations, null, 2) }}</pre>
          <h4>规划</h4>
          <pre class="json">{{ JSON.stringify(last.plan, null, 2) }}</pre>
        </template>
        <p v-else class="hint">发送后显示 run / 工具 / Dify 状态</p>

        <h3 class="mt">最近审计</h3>
        <el-table :data="recent" size="small" max-height="280" empty-text="暂无" @row-click="(row: AgentRunRow) => openReplay(row.runId)">
          <el-table-column prop="createdAt" label="时间" width="160" />
          <el-table-column prop="status" label="状态" width="90" />
          <el-table-column prop="difyStatus" label="Dify" width="90" />
          <el-table-column prop="question" label="问题" min-width="100" show-overflow-tooltip />
        </el-table>
      </aside>
    </div>

    <el-drawer v-model="replayVisible" title="Run 回放" size="520px">
      <div v-loading="replayLoading">
        <template v-if="replay?.run">
          <dl class="meta">
            <dt>runId</dt>
            <dd>{{ replay.run.runId }}</dd>
            <dt>状态</dt>
            <dd>{{ replay.run.status }} · {{ replay.run.planner }}</dd>
            <dt>耗时</dt>
            <dd>{{ replay.run.durationMs ?? '—' }}ms</dd>
            <dt>问题</dt>
            <dd>{{ replay.run.question }}</dd>
            <dt>回答</dt>
            <dd>{{ replay.run.answer || '—' }}</dd>
          </dl>
          <h4>工具调用链</h4>
          <el-empty v-if="!replay.toolCalls?.length" description="无工具调用" />
          <div v-for="(tc, i) in replay.toolCalls || []" :key="i" class="tc-card">
            <div class="tc-head">
              <el-tag size="small" :type="tc.ok === false ? 'danger' : 'success'" effect="light">
                #{{ tc.seqNo ?? i + 1 }} {{ tc.toolName || 'tool' }}
              </el-tag>
              <span>{{ tc.durationMs != null ? tc.durationMs + 'ms' : '' }}</span>
            </div>
            <div v-if="tc.errorMsg" class="tc-err">{{ tc.errorMsg }}</div>
            <pre class="json">入参 {{ tc.argsJson || '—' }}</pre>
            <pre class="json">出参 {{ tc.resultJson || '—' }}</pre>
          </div>
        </template>
        <el-empty v-else-if="!replayLoading" description="无数据" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.page {
  padding: 8px 4px 24px;
  color: #e8f1ff;
}
.assembly {
  margin: 0 0 12px;
}
.layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 14px;
  min-height: 560px;
}
@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
.chat {
  display: flex;
  flex-direction: column;
  border: 1px solid rgba(0, 212, 255, 0.2);
  background: rgba(8, 16, 28, 0.65);
  min-height: 520px;
}
.bubbles {
  flex: 1;
  overflow: auto;
  padding: 14px;
}
.row {
  display: flex;
  margin-bottom: 10px;
}
.row.user {
  justify-content: flex-end;
}
.bubble {
  max-width: 88%;
  padding: 10px 12px;
  border: 1px solid rgba(0, 212, 255, 0.25);
  background: rgba(0, 40, 60, 0.45);
}
.row.user .bubble {
  border-color: rgba(0, 230, 118, 0.35);
  background: rgba(0, 60, 40, 0.35);
}
.row.system .bubble {
  border-color: rgba(250, 173, 20, 0.35);
  background: rgba(60, 40, 0, 0.3);
  max-width: 100%;
}
.tag {
  font-size: 11px;
  color: #7eb8d4;
  margin-bottom: 4px;
}
.bubble pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.55;
}
.composer {
  display: flex;
  gap: 10px;
  padding: 12px;
  border-top: 1px solid rgba(0, 212, 255, 0.15);
  align-items: flex-end;
}
.side {
  border: 1px solid rgba(0, 212, 255, 0.2);
  background: rgba(8, 16, 28, 0.65);
  padding: 12px;
  overflow: auto;
  max-height: 720px;
}
.side h3 {
  margin: 0 0 8px;
  font-size: 13px;
  color: #00d4ff;
}
.side h3.mt {
  margin-top: 16px;
}
.side h4 {
  margin: 10px 0 4px;
  font-size: 12px;
  color: #8b9bb4;
}
.links {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin-bottom: 12px;
}
.meta {
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: 4px 8px;
  font-size: 12px;
  margin: 0;
}
.meta dt {
  color: #8b9bb4;
}
.meta dd {
  margin: 0;
  word-break: break-all;
}
.json {
  margin: 0;
  padding: 8px;
  font-size: 11px;
  background: rgba(0, 0, 0, 0.35);
  overflow: auto;
  max-height: 160px;
  white-space: pre-wrap;
}
.hint {
  color: #8b9bb4;
  font-size: 12px;
}
.tc-card {
  margin-bottom: 10px;
  padding: 8px;
  border: 1px solid rgba(0, 212, 255, 0.2);
  background: rgba(0, 0, 0, 0.25);
}
.tc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
  font-size: 12px;
  color: #8b9bb4;
}
.tc-err {
  color: #f56c6c;
  font-size: 12px;
  margin-bottom: 4px;
}
.route-tag {
  margin: 2px 4px 2px 0;
}
</style>
