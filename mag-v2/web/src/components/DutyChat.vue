<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue';
import { Close, Plus } from '@element-plus/icons-vue';
import { dashboardChat } from '@/api/mag/agent';
import ChatRobotFab from '@/components/ChatRobotFab.vue';

type Bubble = { role: 'user' | 'assistant'; content: string };

const CONV_KEY = 'mag.dashboard.dify.conversationId';

const open = ref(false);
const input = ref('');
const sending = ref(false);
const conversationId = ref('');
const messages = ref<Bubble[]>([
  {
    role: 'assistant',
    content: '值班助手在线。可问在线台数、任务、告警，或地磁知识；下发任务请到飞行任务页确认。'
  }
]);
const listEl = ref<HTMLElement | null>(null);

const phrases = [
  { text: '有问题？', sub: '问值班助手' },
  { text: '需要帮助？', sub: '台数、任务、告警' },
  { text: '说说看', sub: '地磁知识' },
  { text: '值班在线', sub: 'MAG 助手' }
];

onMounted(() => {
  const saved = sessionStorage.getItem(CONV_KEY);
  if (saved) conversationId.value = saved;
});

async function scrollBottom() {
  await nextTick();
  if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight;
}

function resetSession() {
  conversationId.value = '';
  sessionStorage.removeItem(CONV_KEY);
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
    const res = await dashboardChat(q, conversationId.value || undefined);
    const turn = res.data;
    if (turn?.conversationId) {
      conversationId.value = turn.conversationId;
      sessionStorage.setItem(CONV_KEY, turn.conversationId);
    }
    const text =
      turn?.status === 'OK'
        ? (turn.answer || '').trim() || '（空回复）'
        : turn?.note || turn?.answer || '值班助手暂不可用';
    messages.value.push({ role: 'assistant', content: text });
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
</script>

<template>
  <Teleport to="body">
    <ChatRobotFab
      v-if="!open"
      label="值班助手"
      status="值班在线"
      tip-title="需要我做什么？"
      tip-body="点击开始对话，可问在线台数、任务、告警，或地磁知识。"
      :chips="['台账', '告警']"
      :phrases="phrases"
      @open="open = true"
    />

    <aside v-else class="duty-rail">
      <header class="duty-head">
        <div>
          <div class="duty-title">值班助手</div>
          <div class="duty-sub">Duty Chat · MAG</div>
        </div>
        <div class="duty-actions">
          <button type="button" class="duty-icon" title="新会话" @click="resetSession">
            <el-icon><Plus /></el-icon>
          </button>
          <button type="button" class="duty-icon" title="收起" @click="open = false">
            <el-icon><Close /></el-icon>
          </button>
        </div>
      </header>
      <div ref="listEl" class="duty-list">
        <div v-for="(m, i) in messages" :key="i" class="bubble" :class="m.role">
          <div class="bubble-role">{{ m.role === 'user' ? 'YOU' : 'DUTY' }}</div>
          <div class="bubble-body">{{ m.content }}</div>
        </div>
        <div v-if="sending" class="bubble assistant">
          <div class="bubble-role">DUTY</div>
          <div class="bubble-body muted">检索中…</div>
        </div>
      </div>
      <footer class="duty-foot">
        <textarea
          v-model="input"
          rows="2"
          class="duty-input"
          placeholder="输入问题，Enter 发送"
          :disabled="sending"
          @keydown="onEnter"
        />
        <button type="button" class="duty-send" :disabled="sending || !input.trim()" @click="send">
          发送
        </button>
      </footer>
    </aside>
  </Teleport>
</template>

<style scoped>
.duty-rail {
  position: fixed;
  top: 64px;
  right: 16px;
  bottom: 16px;
  width: 380px;
  z-index: 1500;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--hud-border);
  border-left: 3px solid var(--hud-accent);
  background: var(--hud-panel);
  box-shadow: var(--hud-glow);
}
.duty-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-bottom: 1px solid var(--hud-border);
  background: linear-gradient(90deg, var(--hud-accent-dim), transparent 70%);
}
.duty-title {
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.4px;
  color: var(--hud-text);
}
.duty-sub {
  margin-top: 2px;
  font-size: 10px;
  font-family: var(--hud-mono);
  letter-spacing: 0.6px;
  text-transform: uppercase;
  color: var(--hud-muted);
}
.duty-actions {
  display: flex;
  gap: 6px;
}
.duty-icon {
  width: 28px;
  height: 28px;
  border: 1px solid var(--hud-border);
  background: transparent;
  color: var(--hud-muted);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.duty-icon:hover {
  color: var(--hud-accent);
  border-color: var(--hud-accent);
}
.duty-list {
  flex: 1;
  overflow: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.bubble {
  max-width: 92%;
}
.bubble.user {
  align-self: flex-end;
}
.bubble.assistant {
  align-self: flex-start;
}
.bubble-role {
  font-size: 9px;
  font-family: var(--hud-mono);
  letter-spacing: 0.8px;
  color: var(--hud-muted);
  margin-bottom: 4px;
}
.bubble-body {
  padding: 8px 10px;
  font-size: 13px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--hud-text);
  border: 1px solid var(--hud-border);
  background: var(--hud-panel2);
}
.bubble.user .bubble-body {
  border-color: var(--hud-accent);
  background: var(--hud-accent-dim);
}
.bubble-body.muted {
  color: var(--hud-muted);
}
.duty-foot {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-top: 1px solid var(--hud-border);
  align-items: flex-end;
}
.duty-input {
  flex: 1;
  resize: none;
  padding: 8px 10px;
  border: 1px solid var(--hud-border);
  background: var(--hud-panel2);
  color: var(--hud-text);
  font-size: 13px;
  font-family: inherit;
  outline: none;
}
.duty-input:focus {
  border-color: var(--hud-accent);
}
.duty-send {
  height: 36px;
  padding: 0 14px;
  border: 1px solid var(--hud-accent);
  background: var(--hud-accent-dim);
  color: var(--hud-accent);
  font-size: 12px;
  font-family: var(--hud-mono);
  letter-spacing: 0.4px;
  cursor: pointer;
}
.duty-send:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.duty-send:not(:disabled):hover {
  color: #fff;
  box-shadow: var(--hud-glow);
}
</style>
