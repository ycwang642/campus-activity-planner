import { createRouter, createWebHistory } from 'vue-router';
import { ElMessage } from 'element-plus';
import { authStore, initAuth } from '../stores/auth.js';

const AuthView = () => import('../views/AuthView.vue');
const HomeView = () => import('../views/HomeView.vue');
const ActivityDetailView = () => import('../views/ActivityDetailView.vue');
const MyActivitiesView = () => import('../views/MyActivitiesView.vue');
const ProfileView = () => import('../views/ProfileView.vue');
const AdminView = () => import('../views/AdminView.vue');

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior() {
    return { top: 0 };
  },
  routes: [
    {
      path: '/auth',
      name: 'auth',
      component: AuthView,
      meta: { public: true, title: '登录与注册' },
    },
    {
      path: '/',
      name: 'home',
      component: HomeView,
      meta: { requiresAuth: true, title: '校园活动首页' },
    },
    {
      path: '/activities/:id',
      name: 'activity-detail',
      component: ActivityDetailView,
      meta: { requiresAuth: true, title: '活动详情' },
    },
    {
      path: '/my-activities',
      name: 'my-activities',
      component: MyActivitiesView,
      meta: { requiresAuth: true, title: '我的活动计划' },
    },
    {
      path: '/profile',
      name: 'profile',
      component: ProfileView,
      meta: { requiresAuth: true, title: '个人中心' },
    },
    {
      path: '/admin',
      name: 'admin',
      component: AdminView,
      meta: { requiresAuth: true, requiresAdmin: true, title: '管理后台' },
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
});

router.beforeEach(async (to) => {
  await initAuth();

  const isLoggedIn = Boolean(authStore.user);

  if (to.meta.requiresAuth && !isLoggedIn) {
    return {
      name: 'auth',
      query: { redirect: to.fullPath },
    };
  }

  if (to.name === 'auth' && isLoggedIn) {
    return { name: 'home' };
  }

  if (to.meta.requiresAdmin && authStore.user?.role !== 'ADMIN') {
    ElMessage.warning('需要管理员权限才能访问管理后台');
    return { name: 'home' };
  }

  return true;
});

router.afterEach((to) => {
  const baseTitle = '校园活动发现与个人计划平台';
  document.title = to.meta?.title ? `${to.meta.title} · ${baseTitle}` : baseTitle;
});

export default router;
