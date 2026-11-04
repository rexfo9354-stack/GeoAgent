import ElementPlus from 'element-plus';
import 'element-plus/dist/index.css';
// Element Plus 深色变量 → 再由 hud.css 覆写为原型 HUD 调色板（顺序不可颠倒）
import 'element-plus/theme-chalk/dark/css-vars.css';
import { createPinia } from 'pinia';
import { createApp } from 'vue';
import App from './App.vue';
import { hasPerm } from './directive/hasPerm';
import router from './router';
import './styles/index.css';
import './styles/hud.css';

const app = createApp(App);
app.use(createPinia());
app.use(router);
app.use(ElementPlus);
// 按钮级权限：v-has-perm="'system:user:add'"（无权限直接移除 DOM，由后端 403 兜底）
app.directive('has-perm', hasPerm);
app.mount('#app');
