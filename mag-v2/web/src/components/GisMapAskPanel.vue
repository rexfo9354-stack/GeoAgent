<script setup lang="ts">
import { nextTick, ref, watch } from 'vue';
import { Close, Plus } from '@element-plus/icons-vue';
import { gisAsk, type GisAskResult, type GisMapContext, type GisSceneCommand } from '@/api/mag/agent';
import ChatRobotFab from '@/components/ChatRobotFab.vue';

const props = defineProps<{
  mapContext: GisMapContext;
  applySceneCommands: (cmds: GisSceneCommand[]) => string[];
}>();

type Bubble = {
  role: 'user' | 'assistant';
  content: string;
  intent?: string;
  executed?: string[];
  citations?: GisAskResult['citations'];
};

type ForceMode = '' | 'knowledge' | 'business' | 'scene';

const CONV_KEY = 'mag.gisAsk.conversationId';

const open = ref(false);
const input = ref('');
const sending = ref(false);
const forceMode = ref<ForceMode>('');
const conversationId = ref(sessionStorage.getItem(CONV_KEY) || '');
const messages = ref<Bubble[]>([
  {
    role: 'assistant',
    content:
      '地磁智航 · GIS 助手在线。可问知识、查设备/任务，或说「切到双屏」「飞到 121.47, 31.23」「聚焦 UAV-001」。'
  }
]);
const listEl = ref<HTMLElement | null>(null);

const phrases = [
  { text: '有问题？', sub: '问智航' },
  { text: '需要帮助？', sub: '知识、设备、场景' },
  { text: '说说看', sub: '切屏、飞行、聚焦' },
  { text: '智航在线', sub: '地磁 GIS 助手' }
];

watch(
  () => conversationId.value,
  (v) => {
    if (v) sessionStorage.setItem(CONV_KEY, v);
    else sessionStorage.removeItem(CONV_KEY);
  }
);

async function scrollBottom() {
  await nextTick();
  if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight;
}

function resetSession() {
  conversationId.value = '';
  messages.value = [
    {
      role: 'assistant',
      content: '已新开会话。继续提问即可。'
    }
  ];
}

async function send() {
  const q = input.value.trim();
  if (!q || sending.value) return;
  input.value = '';
  messages.value.push({ role: 'user', content: q });
  sending.value = true;
  await scrollBottom();
  try {
    const res = await gisAsk(q, {
      conversationId: conversationId.value || undefined,
      forceMode: forceMode.value || undefined,
      mapContext: props.mapContext
    });
    const data = res.data;
    if (data?.conversationId) conversationId.value = data.conversationId;
    const executed = props.applySceneCommands(data?.sceneCommands || []);
    messages.value.push({
      role: 'assistant',
      content: (data?.answer || '').trim() || '（空回复）',
      intent: data?.intent,
      executed,
      citations: data?.citations
    });
  } catch (e) {
    messages.value.push({
      role: 'assistant',
      content: e instanceof Error ? e.message : '请求失败'
    });
  } finally {
    sending.value = false;
    await scrollBottom();
  }
}

function onEnter(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault();
    void send();
  }
}

function setMode(m: ForceMode) {
  forceMode.value = forceMode.value === m ? '' : m;
}
</script>

<template>
  <Teleport to="body">
    <ChatRobotFab
      v-if="!open"
      label="智航对话"
      status="智航在线"
      tip-title="需要我做什么？"
      tip-body="点击开始对话，可问知识、查设备，或控制地图。"
      :chips="['知识', '场景']"
      :phrases="phrases"
      @open="open = true"
    />

    <aside v-else class="gis-rail">
      <header class="gis-head">
        <div>
          <div class="gis-title">智航对话</div>
          <div class="gis-sub">地磁智航 · GIS</div>
        </div>
        <div class="gis-actions">
          <button type="button" class="gis-icon" title="新会话" @click="resetSession">
            <el-icon><Plus /></el-icon>
          </button>
          <button type="button" class="gis-icon" title="收起" @click="open = false">
            <el-icon><Close /></el-icon>
          </button>
        </div>
      </header>

      <div class="gis-chips">
        <button type="button" class="chip" :class="{ on: forceMode === 'knowledge' }" @click="setMode('knowledge')">
          知识
        </button>
        <button type="button" class="chip" :class="{ on: forceMode === 'business' }" @click="setMode('business')">
          业务
        </button>
        <button type="button" class="chip" :class="{ on: forceMode === 'scene' }" @click="setMode('scene')">
          场景
        </button>
      </div>

      <div ref="listEl" class="gis-list">
        <div v-for="(m, i) in messages" :key="i" class="bubble" :class="m.role">
          <div class="bubble-role">
            {{ m.role === 'user' ? 'YOU' : '智航' }}
            <span v-if="m.intent" class="intent-tag">{{ m.intent }}</span>
          </div>
          <div class="bubble-body">{{ m.content }}</div>
          <div v-if="m.executed?.length" class="exec-bar">已执行：{{ m.executed.join(' · ') }}</div>
          <div v-if="m.citations?.length" class="cite-box">
            <a
              v-for="(c, ci) in m.citations.slice(0, 3)"
              :key="ci"
              class="cite"
              :href="c.link || '/pp/knowledge'"
              target="_blank"
              rel="noopener"
            >
              {{ c.title || '知识条目' }}
            </a>
          </div>
        </div>
        <div v-if="sending" class="bubble assistant">
          <div class="bubble-role">智航</div>
          <div class="bubble-body muted">思考中…</div>
        </div>
      </div>

      <footer class="gis-foot">
        <textarea
          v-model="input"
          rows="2"
          class="gis-input"
          placeholder="输入问题，Enter 发送"
          :disabled="sending"
          @keydown="onEnter"
        />
        <button type="button" class="gis-send" :disabled="sending || !input.trim()" @click="send">
          发送
        </button>
      </footer>
    </aside>
  </Teleport>
</template>

<style scoped>
.gis-rail {
  position: fixed;
  top: 64px;
  right: 16px;
  bottom: 16px;
  width: 400px;
  z-index: 1500;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--hud-border, #1e3a5f);
  border-left: 3px solid var(--hud-accent, #00d4ff);
  background: var(--hud-panel, #0c1018);
  box-shadow: var(--hud-glow);
}
.gis-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-bottom: 1px solid var(--hud-border, #1e3a5f);
  background: linear-gradient(90deg, rgba(0, 212, 255, 0.12), transparent 70%);
}
.gis-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--hud-text, #e6edf3);
}
.gis-sub {
  margin-top: 2px;
  font-size: 10px;
  font-family: var(--hud-mono, ui-monospace, monospace);
  letter-spacing: 0.6px;
  text-transform: uppercase;
  color: var(--hud-muted, #8b949e);
}
.gis-actions {
  display: flex;
  gap: 6px;
}
.gis-icon {
  width: 28px;
  height: 28px;
  border: 1px solid var(--hud-border, #1e3a5f);
  background: transparent;
  color: var(--hud-muted, #8b949e);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.gis-icon:hover {
  color: var(--hud-accent, #00d4ff);
  border-color: var(--hud-accent, #00d4ff);
}
.gis-chips {
  display: flex;
  gap: 6px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--hud-border, #1e3a5f);
}
.chip {
  border: 1px solid var(--hud-border, #1e3a5f);
  background: transparent;
  color: var(--hud-muted, #8b949e);
  font-size: 12px;
  padding: 2px 10px;
  cursor: pointer;
}
.chip.on {
  border-color: var(--hud-accent, #00d4ff);
  color: var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.1);
}
.gis-list {
  flex: 1;
  overflow: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.bubble {
  max-width: 94%;
}
.bubble.user {
  align-self: flex-end;
}
.bubble.assistant {
  align-self: flex-start;
}
.bubble-role {
  font-size: 9px;
  font-family: var(--hud-mono, ui-monospace, monospace);
  letter-spacing: 0.8px;
  color: var(--hud-muted, #8b949e);
  margin-bottom: 4px;
  display: flex;
  gap: 6px;
  align-items: center;
}
.intent-tag {
  border: 1px solid var(--hud-border, #1e3a5f);
  padding: 0 4px;
  font-size: 9px;
  color: var(--hud-accent, #00d4ff);
}
.bubble-body {
  padding: 8px 10px;
  font-size: 13px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--hud-text, #e6edf3);
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel2, #161b22);
}
.bubble.user .bubble-body {
  border-color: var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.1);
}
.bubble-body.muted {
  color: var(--hud-muted, #8b949e);
}
.exec-bar {
  margin-top: 4px;
  font-size: 11px;
  color: var(--hud-accent, #00d4ff);
}
.cite-box {
  margin-top: 6px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.cite {
  font-size: 11px;
  color: var(--hud-accent, #00d4ff);
  text-decoration: none;
}
.cite:hover {
  text-decoration: underline;
}
.gis-foot {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-top: 1px solid var(--hud-border, #1e3a5f);
  align-items: flex-end;
}
.gis-input {
  flex: 1;
  resize: none;
  padding: 8px 10px;
  border: 1px solid var(--hud-border, #1e3a5f);
  background: var(--hud-panel2, #161b22);
  color: var(--hud-text, #e6edf3);
  font-size: 13px;
  font-family: inherit;
  outline: none;
}
.gis-input:focus {
  border-color: var(--hud-accent, #00d4ff);
}
.gis-send {
  height: 36px;
  padding: 0 14px;
  border: 1px solid var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.12);
  color: var(--hud-accent, #00d4ff);
  font-size: 12px;
  cursor: pointer;
}
.gis-send:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
</style>
