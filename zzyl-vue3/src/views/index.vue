<template>
  <div class="app-container home">
    <h2>{{ title }}</h2>
    <p>{{ userStore.nickName || userStore.name }}，欢迎回来。</p>
    <nav aria-label="常用功能">
      <router-link to="/user/profile">
        <svg-icon icon-class="user" /> 个人中心
      </router-link>
      <router-link v-hasPermi="['system:user:list']" to="/system/user">
        <svg-icon icon-class="peoples" /> 用户管理
      </router-link>
      <router-link v-hasPermi="['monitor:server:list']" to="/monitor/server">
        <svg-icon icon-class="server" /> 服务监控
      </router-link>
      <router-link v-hasPermi="['tool:gen:list']" to="/tool/gen">
        <svg-icon icon-class="code" /> 代码生成
      </router-link>
    </nav>
  </div>
</template>

<script setup name="Index">
import useUserStore from '@/store/modules/user'

const title = import.meta.env.VITE_APP_TITLE
const userStore = useUserStore()
</script>

<style scoped lang="scss">
.home {
  padding: 32px;
  color: var(--el-text-color-primary);

  h2 {
    margin: 0 0 12px;
  }

  p {
    color: var(--el-text-color-regular);
  }

  nav {
    display: flex;
    flex-wrap: wrap;
    gap: 24px;
    border-top: 1px solid var(--el-border-color-light);
    margin-top: 24px;
    padding-top: 20px;
  }

  a {
    color: var(--el-color-primary);
    font-size: 14px;

    &:hover {
      text-decoration: underline;
    }
  }
}
</style>
