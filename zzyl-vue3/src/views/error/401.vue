<template>
  <StatusPage code="401" heading="没有页面访问权限" hint="如需访问，请联系管理员开通权限。">
    <el-button v-if="!route.query.noGoBack" size="large" @click="router.back()">返回上一页</el-button>
  </StatusPage>
</template>

<script setup>
import StatusPage from './StatusPage.vue'

const route = useRoute()
const router = useRouter()
</script>
