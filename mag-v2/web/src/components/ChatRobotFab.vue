<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue';

export type ChatPhrase = { text: string; sub: string };

const props = withDefaults(
  defineProps<{
    label: string;
    status: string;
    tipTitle: string;
    tipBody: string;
    chips?: string[];
    phrases: ChatPhrase[];
  }>(),
  { chips: () => [] }
);

const emit = defineEmits<{ open: [] }>();

const phraseIndex = ref(0);
const scrolling = ref(false);
let phraseTimer = 0;
let scrollTimer = 0;

function onWindowScroll() {
  scrolling.value = true;
  window.clearTimeout(scrollTimer);
  scrollTimer = window.setTimeout(() => {
    scrolling.value = false;
  }, 300);
}

onMounted(() => {
  phraseTimer = window.setInterval(() => {
    if (!props.phrases.length) return;
    phraseIndex.value = (phraseIndex.value + 1) % props.phrases.length;
  }, 4000);
  window.addEventListener('scroll', onWindowScroll, { passive: true });
});

onUnmounted(() => {
  window.clearInterval(phraseTimer);
  window.clearTimeout(scrollTimer);
  window.removeEventListener('scroll', onWindowScroll);
});
</script>

<template>
  <button
    type="button"
    class="chat-fab"
    :class="{ scrolling }"
    :title="label"
    :aria-label="label"
    @click="emit('open')"
  >
    <span class="fab-tip">
      <span class="fab-tip-status"><i></i>{{ status }}</span>
      <b>{{ tipTitle }}</b>
      <span class="fab-tip-body">{{ tipBody }}</span>
      <span v-if="chips.length" class="fab-tip-chips">
        <em v-for="chip in chips" :key="chip">{{ chip }}</em>
      </span>
    </span>
    <span class="fab-orb">
      <span class="ring dash"></span>
      <span class="ring pulse"></span>
      <span class="glow"></span>
      <span class="ring hover-a"></span>
      <span class="ring hover-b"></span>
      <span class="face">
        <span class="face-bg"></span>
        <span class="face-sheen"></span>
        <svg class="fab-bot" viewBox="0 0 64 64" fill="none" aria-hidden="true">
          <rect x="14" y="18" width="36" height="32" rx="8" fill="currentColor" fill-opacity="0.95" />
          <line x1="32" y1="18" x2="32" y2="10" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" />
          <circle class="antenna" cx="32" cy="8" r="4" fill="currentColor" />
          <circle cx="24" cy="32" r="5" fill="#0a0f14" />
          <circle cx="40" cy="32" r="5" fill="#0a0f14" />
          <circle class="eye eye-l" cx="24" cy="32" r="2.5" fill="#3AF2C2" />
          <circle class="eye eye-r" cx="40" cy="32" r="2.5" fill="#3AF2C2" />
          <rect class="mouth-idle" x="24" y="42" width="16" height="4" rx="2" fill="#3AF2C2" fill-opacity="0.8" />
          <g class="mouth-bars">
            <rect class="bar" x="20" y="38" width="3" height="8" rx="1.5" fill="#3AF2C2" />
            <rect class="bar" x="26" y="36" width="3" height="10" rx="1.5" fill="#3AF2C2" />
            <rect class="bar" x="32" y="35" width="3" height="11" rx="1.5" fill="#3AF2C2" />
            <rect class="bar" x="38" y="37" width="3" height="9" rx="1.5" fill="#3AF2C2" />
          </g>
          <rect x="6" y="26" width="8" height="16" rx="3" fill="currentColor" fill-opacity="0.7" />
          <rect x="50" y="26" width="8" height="16" rx="3" fill="currentColor" fill-opacity="0.7" />
        </svg>
        <span class="live"><i></i></span>
      </span>
    </span>
    <span :key="phraseIndex" class="fab-copy">
      <b>{{ phrases[phraseIndex]?.text }}</b>
      <small>{{ phrases[phraseIndex]?.sub }}</small>
    </span>
    <span class="fab-meter"><i :key="phraseIndex"></i></span>
  </button>
</template>

<style scoped>
.chat-fab {
  position: fixed;
  right: 24px;
  bottom: 24px;
  z-index: 1500;
  width: 112px;
  padding: 0;
  border: 0;
  background: transparent;
  color: #fff;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  transition: transform 0.25s ease;
}
.chat-fab.scrolling {
  transform: scale(0.95);
}
.fab-orb {
  position: relative;
  width: 80px;
  height: 80px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.ring,
.glow {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}
.ring.dash {
  inset: -8px;
  border: 2px dashed rgba(58, 242, 194, 0.3);
  animation: fab-spin 20s linear infinite;
}
.chat-fab:hover .ring.dash {
  border-color: rgba(58, 242, 194, 0.6);
  animation-duration: 3s;
}
.ring.pulse {
  inset: 0;
  border: 1px solid rgba(58, 242, 194, 0.4);
  animation: fab-pulse 3s ease-in-out infinite;
}
.glow {
  inset: -4px;
  background: radial-gradient(circle, rgba(58, 242, 194, 0.3) 0%, transparent 70%);
  animation: fab-glow 2s ease-in-out infinite;
}
.ring.hover-a,
.ring.hover-b {
  opacity: 0;
}
.ring.hover-a {
  inset: -4px;
  border: 2px solid rgba(58, 242, 194, 0.5);
}
.ring.hover-b {
  inset: -12px;
  border: 1px solid rgba(58, 242, 194, 0.3);
}
.chat-fab:hover .ring.hover-a {
  animation: fab-hover-a 1s ease-in-out infinite;
}
.chat-fab:hover .ring.hover-b {
  animation: fab-hover-b 1.5s ease-in-out infinite;
}
.face {
  position: relative;
  width: 64px;
  height: 64px;
  border-radius: 50%;
  transition: transform 0.25s cubic-bezier(0.2, 0.8, 0.2, 1);
}
.chat-fab:hover .face {
  transform: scale(1.1);
}
.face-bg,
.face-sheen {
  position: absolute;
  border-radius: 50%;
}
.face-bg {
  inset: 0;
  background: linear-gradient(135deg, #6b5cff 0%, rgba(107, 92, 255, 0.8) 55%, #3af2c2 100%);
}
.face-sheen {
  inset: 4px;
  background: linear-gradient(135deg, rgba(58, 242, 194, 0.2), transparent 70%);
}
.fab-bot {
  position: absolute;
  inset: 0;
  margin: auto;
  width: 36px;
  height: 36px;
  filter: drop-shadow(0 4px 6px rgba(0, 0, 0, 0.35));
  transition: transform 0.2s ease;
}
.chat-fab:hover .fab-bot {
  transform: scale(1.1);
}
.antenna {
  animation: fab-blink 1.5s ease-in-out infinite;
}
.eye-l {
  animation: fab-blink 1s ease-in-out infinite;
}
.eye-r {
  animation: fab-blink 1s ease-in-out infinite 0.2s;
}
.mouth-bars {
  display: none;
}
.chat-fab:hover .mouth-idle {
  display: none;
}
.chat-fab:hover .mouth-bars {
  display: inline;
}
.bar {
  transform-box: fill-box;
  transform-origin: center;
  animation: fab-eq 0.35s ease-in-out infinite;
}
.bar:nth-child(2) {
  animation-delay: 0.05s;
}
.bar:nth-child(3) {
  animation-delay: 0.1s;
}
.bar:nth-child(4) {
  animation-delay: 0.15s;
}
.live {
  position: absolute;
  top: -4px;
  right: -4px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: #3af2c2;
  border: 2px solid #0a0f14;
  display: flex;
  align-items: center;
  justify-content: center;
  animation: fab-live 2s ease-in-out infinite;
}
.live i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #fff;
}
.fab-copy {
  width: 96px;
  margin-top: 8px;
  text-align: center;
  animation: fab-copy-in 0.3s ease;
}
.fab-copy b {
  display: block;
  font-size: 12px;
  font-weight: 600;
  color: #3af2c2;
  line-height: 1.2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.chat-fab:hover .fab-copy b {
  color: #fff;
}
.fab-copy small {
  display: block;
  margin-top: 2px;
  font-family: ui-monospace, monospace;
  font-size: 10px;
  color: rgba(255, 255, 255, 0.5);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.fab-meter {
  width: 48px;
  height: 4px;
  margin-top: 8px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  overflow: hidden;
}
.fab-meter i {
  display: block;
  height: 100%;
  width: 0;
  border-radius: 999px;
  background: #3af2c2;
  animation: fab-meter 4s linear;
}
.fab-tip {
  position: absolute;
  right: calc(100% + 16px);
  top: 8px;
  width: 220px;
  padding: 14px 16px;
  border-radius: 16px;
  background: rgba(12, 16, 24, 0.95);
  border: 1px solid rgba(58, 242, 194, 0.3);
  box-shadow: 0 16px 40px rgba(58, 242, 194, 0.16);
  text-align: left;
  opacity: 0;
  pointer-events: none;
  transform: translateX(12px);
  transition: opacity 0.25s ease, transform 0.25s ease;
}
.fab-tip::after {
  content: '';
  position: absolute;
  top: 28px;
  right: -5px;
  width: 10px;
  height: 10px;
  background: rgba(12, 16, 24, 0.95);
  border-right: 1px solid rgba(58, 242, 194, 0.3);
  border-top: 1px solid rgba(58, 242, 194, 0.3);
  transform: rotate(45deg);
}
.chat-fab:hover .fab-tip,
.chat-fab:focus-visible .fab-tip {
  opacity: 1;
  transform: translateX(0);
}
.fab-tip-status {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  color: #3af2c2;
  font-family: ui-monospace, monospace;
  font-size: 11px;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}
.fab-tip-status i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #3af2c2;
  animation: fab-live 1.5s ease-in-out infinite;
}
.fab-tip b {
  display: block;
  margin-bottom: 4px;
  font-size: 14px;
  color: #fff;
}
.fab-tip-body {
  display: block;
  font-size: 12px;
  line-height: 1.45;
  color: rgba(255, 255, 255, 0.6);
}
.fab-tip-chips {
  display: flex;
  gap: 6px;
  margin-top: 10px;
}
.fab-tip-chips em {
  padding: 3px 8px;
  border-radius: 999px;
  font-style: normal;
  font-size: 11px;
  color: #a78bfa;
  background: rgba(107, 92, 255, 0.2);
  border: 1px solid rgba(107, 92, 255, 0.35);
}
.fab-tip-chips em:last-child {
  color: #3af2c2;
  background: rgba(58, 242, 194, 0.15);
  border: 1px solid rgba(58, 242, 194, 0.3);
}
@keyframes fab-spin {
  to {
    transform: rotate(360deg);
  }
}
@keyframes fab-pulse {
  0%,
  100% {
    transform: scale(1);
    opacity: 0.5;
  }
  50% {
    transform: scale(1.5);
    opacity: 0;
  }
}
@keyframes fab-glow {
  0%,
  100% {
    opacity: 0.5;
    transform: scale(1);
  }
  50% {
    opacity: 0.8;
    transform: scale(1.1);
  }
}
@keyframes fab-hover-a {
  0%,
  100% {
    transform: scale(1);
    opacity: 0.5;
  }
  50% {
    transform: scale(1.3);
    opacity: 0;
  }
}
@keyframes fab-hover-b {
  0%,
  100% {
    transform: scale(1);
    opacity: 0.3;
  }
  50% {
    transform: scale(1.4);
    opacity: 0;
  }
}
@keyframes fab-blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.45;
  }
}
@keyframes fab-live {
  0%,
  100% {
    transform: scale(1);
  }
  50% {
    transform: scale(1.12);
  }
}
@keyframes fab-eq {
  0%,
  100% {
    transform: scaleY(0.55);
  }
  50% {
    transform: scaleY(1.15);
  }
}
@keyframes fab-copy-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}
@keyframes fab-meter {
  from {
    width: 0;
  }
  to {
    width: 100%;
  }
}
@media (prefers-reduced-motion: reduce) {
  .ring,
  .glow,
  .live,
  .antenna,
  .eye,
  .bar,
  .fab-meter i,
  .fab-tip-status i {
    animation: none;
  }
}
</style>
