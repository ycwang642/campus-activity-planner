<template>
  <header class="navbar-wrap">
    <div class="navbar-inner">
      <div class="navbar-left">
        <router-link to="/" class="brand">校园活动平台</router-link>

        <nav class="nav-links" aria-label="主导航">
          <router-link to="/" class="nav-link" exact-active-class="is-active">
            活动首页
          </router-link>
          <router-link to="/my-activities" class="nav-link" active-class="is-active">
            我的活动
          </router-link>
          <router-link to="/profile" class="nav-link" active-class="is-active">
            个人中心
          </router-link>
          <router-link
            v-if="authStore.user?.role === 'ADMIN'"
            to="/admin"
            class="nav-link"
            active-class="is-active"
          >
            活动管理
          </router-link>
        </nav>
      </div>

      <div class="nav-user">
        <router-link to="/profile" class="user-name">
          {{ authStore.user?.displayName || authStore.user?.username }}
        </router-link>
        <span v-if="authStore.user?.role === 'ADMIN'" class="role-badge">管理员</span>
        <span class="divider">·</span>
        <button
          type="button"
          class="logout-link"
          :disabled="loggingOut"
          @click="handleLogout"
        >
          退出
        </button>

        <button
          type="button"
          class="mobile-menu-btn"
          @click="mobileOpen = !mobileOpen"
        >
          菜单
        </button>
      </div>
    </div>

    <div v-if="mobileOpen" class="mobile-drawer">
      <router-link to="/" class="mobile-link" @click="mobileOpen = false">活动首页</router-link>
      <router-link to="/my-activities" class="mobile-link" @click="mobileOpen = false">我的活动</router-link>
      <router-link to="/profile" class="mobile-link" @click="mobileOpen = false">个人中心</router-link>
      <router-link
        v-if="authStore.user?.role === 'ADMIN'"
        to="/admin"
        class="mobile-link"
        @click="mobileOpen = false"
      >
        活动管理
      </router-link>
    </div>
  </header>
</template>

<script setup>
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { authStore, logoutAccount } from '../stores/auth.js';

const router = useRouter();
const loggingOut = ref(false);
const mobileOpen = ref(false);

async function handleLogout() {
  if (loggingOut.value) return;
  loggingOut.value = true;
  try {
    await logoutAccount();
    ElMessage.success('已退出登录');
    router.replace({ name: 'auth' });
  } catch {
    router.replace({ name: 'auth' });
  } finally {
    loggingOut.value = false;
  }
}
</script>

<style scoped>
.navbar-wrap {
  position: sticky;
  top: 0;
  z-index: 50;
  background: #ffffff;
  border-bottom: 1px solid var(--cap-border);
}

.navbar-inner {
  max-width: var(--cap-max-width);
  margin: 0 auto;
  height: 54px;
  padding: 0 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.navbar-left {
  display: flex;
  align-items: center;
  gap: 28px;
}

.brand {
  font-size: 16px;
  font-weight: 700;
  color: var(--cap-primary);
  letter-spacing: 0.02em;
  flex-shrink: 0;
}

.nav-links {
  display: flex;
  align-items: center;
  gap: 20px;
  height: 54px;
}

.nav-link {
  height: 54px;
  display: inline-flex;
  align-items: center;
  font-size: 14px;
  color: var(--cap-text-secondary);
  border-bottom: 2px solid transparent;
  transition: color 0.15s ease, border-color 0.15s ease;
}

.nav-link:hover {
  color: var(--cap-primary);
}

.nav-link.is-active {
  color: var(--cap-primary);
  font-weight: 600;
  border-bottom-color: var(--cap-primary);
}

.nav-user {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.user-name {
  color: var(--cap-text);
  font-weight: 500;
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-name:hover {
  color: var(--cap-primary);
}

.role-badge {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 3px;
  background: var(--cap-primary-soft);
  color: var(--cap-primary);
}

.divider {
  color: var(--cap-border-strong);
}

.logout-link {
  border: none;
  background: none;
  padding: 2px 4px;
  font-size: 13px;
  color: var(--cap-text-muted);
  cursor: pointer;
}

.logout-link:hover {
  color: var(--cap-danger);
}

.mobile-menu-btn {
  display: none;
  border: 1px solid var(--cap-border);
  background: #fff;
  border-radius: 4px;
  padding: 4px 10px;
  font-size: 13px;
  color: var(--cap-text-secondary);
  cursor: pointer;
}

.mobile-drawer {
  display: none;
}

@media (max-width: 760px) {
  .nav-links,
  .user-name,
  .divider {
    display: none;
  }

  .mobile-menu-btn {
    display: inline-flex;
  }

  .mobile-drawer {
    display: flex;
    flex-direction: column;
    padding: 8px 16px 12px;
    border-top: 1px solid var(--cap-border);
    background: #fff;
    gap: 2px;
  }

  .mobile-link {
    padding: 9px 10px;
    border-radius: 4px;
    font-size: 14px;
    color: var(--cap-text-secondary);
  }

  .mobile-link.router-link-active {
    background: var(--cap-primary-soft);
    color: var(--cap-primary);
    font-weight: 600;
  }
}
</style>
