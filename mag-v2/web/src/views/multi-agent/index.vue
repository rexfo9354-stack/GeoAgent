<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { agentMultiRun, agentRecentRuns, type AgentMultiResult, type AgentRunRow } from '@/api/mag/agent';

type Bubble = {
  role: 'user' | 'assistant' | 'system';
  content: string;
  meta?: string;
};

const input = ref('');
const loading = ref(false);
const bubbles = ref<Bubble[]>([
  {
    role: 'system',
    content:
      '多智能体 Supervisor 编排：总调度智能体会自动识别你的问题类型，路由到设备运维 / 地磁知识 / 空间天气三个专业子智能体，依次调度并汇总成最终答复。'
  }
]);
const multiResult = ref<AgentMultiResult | null>(null);
const recent = ref<AgentRunRow[]>([]);
const listEl = ref<HTMLElement | null>(null);

/** 三个子智能体能力说明，用于顶部展示 */
const SUBAGENTS = [
  {
    key: 'device-ops',
    name: '设备运维智能体',
    desc: '设备在线状态、活动告警、飞行任务、任务派发',
    tone: '#00e676'
  },
  {
    key: 'knowledge',
    name: '知识检索智能体',
    desc: '地磁探测原理、操作规范、专业文档检索',
    tone: '#00d4ff'
  },
  {
    key: 'space-weather',
    name: '空间天气智能体',
    desc: 'Kp 指数、磁暴窗口、NOAA SWPC 等级',
    tone: '#ffc107'
  }
] as const;

const PRESETS = [
  '当前平台有多少台在线设备，有没有活动告警？',
  '地磁探测的基本原理是什么？',
  '当前 Kp 指数是多少，磁暴等级如何？',
  '最近的磁暴对在飞无人机任务有影响吗？'
];

async function scrollBottom() {
  await nextTick();
  if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight;
}

async function loadRecent() {
  try {
    const res = await agentRecentRuns(10);
    recent.value = res.data ?? [];
  } catch {
    /* ignore */
  }
}

async function send(q?: string) {
  const question = (q ?? input.value).trim();
  if (!question) {
    ElMessage.warning('请输入问题');
    return;
  }
  bubbles.value.push({ role: 'user', content: question });
  bubbles.value.push({ role: 'assistant', content: '', meta: 'Supervisor 编排' });
  const aiIndex = bubbles.value.length - 1;
  loading.value = true;
  input.value = '';
  multiResult.value = null;
  await scrollBottom();
  try {
    const res = await agentMultiRun(question);
    const data = res.data;
    const ai = bubbles.value[aiIndex];
    if (ai) {
      ai.content = data?.answer ?? '';
      if (data?.degraded) ai.meta = 'Supervisor 编排 · 降级';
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
    await loadRecent();
  }
}

function resetChat() {
  multiResult.value = null;
  bubbles.value = [
    {
      role: 'system',
      content:
        '多智能体 Supervisor 编排：总调度智能体会自动识别你的问题类型，路由到设备运维 / 地磁知识 / 空间天气三个专业子智能体，依次调度并汇总成最终答复。'
    }
  ];
}

onMounted(loadRecent);
</script>

<template>
  <div class="page">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="多智能体编排（Supervisor 路由式）"
      description="总调度智能体依据问题类型动态路由，多轮调度子智能体后汇总。三个子智能体各自绑定专属工具面，数字必须来自工具返回，禁止编造。"
    />

    <div class="agents">
      <div v-for="a in SUBAGENTS" :key="a.key" class="agent-card">
        <span class="dot" :style="{ background: a.tone }" />
        <div>
          <div class="agent-name">{{ a.name }}</div>
          <div class="agent-desc">{{ a.desc }}</div>
        </div>
      </div>
    </div>

    <div class="presets">
      <span class="preset-label">快捷提问：</span>
      <el-button v-for="p in PRESETS" :key="p" link type="primary" size="small" @click="send(p)">
        {{ p }}
      </el-button>
    </div>

    <div class="layout">
      <section class="chat">
        <div ref="listEl" class="bubbles">
          <div v-for="(b, i) in bubbles" :key="i" class="row" :class="b.role">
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
            placeholder="输入问题，Supervisor 会自动路由到设备运维 / 知识检索 / 空间天气智能体，跨领域问题会依次调度多个智能体"
            @keydown.ctrl.enter="send()"
          />
          <el-button type="primary" :loading="loading" @click="send()">发送</el-button>
          <el-button :disabled="loading" @click="resetChat">新对话</el-button>
        </div>
      </section>

      <aside class="side">
        <h3>本次编排</h3>
        <template v-if="multiResult">
          <dl class="meta">
            <dt>模式</dt>
            <dd>{{ multiResult.mode }} {{ multiResult.degraded ? '· 降级' : '' }}</dd>
            <dt>路由到</dt>
            <dd>
              <el-tag v-for="a in multiResult.routedAgents || []" :key="a" size="small" effect="light" class="route-tag">
                {{ a }}
              </el-tag>
              <span v-if="!multiResult.routedAgents?.length" class="hint">—</span>
            </dd>
            <dt>耗时</dt>
            <dd>{{ multiResult.elapsedMs ?? '—' }}ms</dd>
            <dt>runId</dt>
            <dd class="runid">{{ multiResult.runId || '—' }}</dd>
          </dl>

          <template v-if="multiResult.trace?.length">
            <h4>调度 Trace</h4>
            <div class="tc-card" v-for="(t, i) in multiResult.trace" :key="i">
              <div class="tc-head">
                <el-tag size="small" effect="plain">{{ t.agent }}</el-tag>
                <span>{{ t.ms }}ms</span>
              </div>
              <div class="tc-seq">第 {{ i + 1 }} 步</div>
            </div>
          </template>
          <div v-if="multiResult.error" class="tc-err">错误：{{ multiResult.error }}</div>
        </template>
        <p v-else class="hint">发送后显示 Supervisor 的路由结果与调度 Trace</p>

        <h3 class="mt">最近运行</h3>
        <el-table :data="recent" size="small" max-height="300" empty-text="暂无">
          <el-table-column prop="createdAt" label="时间" width="150" />
          <el-table-column prop="status" label="状态" width="80" />
          <el-table-column prop="question" label="问题" min-width="120" show-overflow-tooltip />
        </el-table>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.page {
  padding: 8px 4px 24px;
  color: #e8f1ff;
}
.agents {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin: 14px 0;
}
.agent-card {
  flex: 1 1 220px;
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 12px 14px;
  border: 1px solid rgba(0, 212, 255, 0.2);
  background: rgba(8, 16, 28, 0.65);
}
.dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-top: 5px;
  flex-shrink: 0;
}
.agent-name {
  font-size: 14px;
  font-weight: 600;
  color: #e8f1ff;
}
.agent-desc {
  font-size: 12px;
  color: #8b9bb4;
  margin-top: 2px;
}
.presets {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: 12px;
}
.preset-label {
  font-size: 12px;
  color: #8b9bb4;
  margin-right: 4px;
}
.layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 14px;
  min-height: 520px;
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
  min-height: 500px;
}
.bubbles {
  flex: 1;
  overflow: auto;
  padding: 14px;
  max-height: 620px;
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
.runid {
  font-family: monospace;
  font-size: 11px;
}
.hint {
  color: #8b9bb4;
  font-size: 12px;
}
.route-tag {
  margin: 2px 4px 2px 0;
}
.tc-card {
  margin-bottom: 8px;
  padding: 8px;
  border: 1px solid rgba(0, 212, 255, 0.2);
  background: rgba(0, 0, 0, 0.25);
}
.tc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
  font-size: 12px;
  color: #8b9bb4;
}
.tc-seq {
  font-size: 11px;
  color: #6b8299;
}
.tc-err {
  color: #f56c6c;
  font-size: 12px;
  margin-top: 6px;
}
</style>
