import { createApp } from 'vue';
import ElementPlus, { ElMessage } from 'element-plus';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import 'element-plus/dist/index.css';
import App from './App.vue';
import router from './router/index.js';
import { setAuthRequiredHandler } from './api/client.js';
import { clearAuthSession } from './stores/auth.js';
import './styles/main.css';

setAuthRequiredHandler(() => {
  const wasLoggedIn = Boolean(router.currentRoute.value.meta?.requiresAuth);
  clearAuthSession();
  if (wasLoggedIn && router.currentRoute.value.name !== 'auth') {
    ElMessage.warning('登录状态已失效，请重新登录');
    router.replace({
      name: 'auth',
      query: { redirect: router.currentRoute.value.fullPath },
    });
  }
});

const app = createApp(App);
app.use(router);
app.use(ElementPlus, { locale: zhCn });
app.mount('#app');
