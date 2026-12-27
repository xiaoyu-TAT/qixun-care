<template>
  <div class="app-container profile-page" aria-label="个人中心">
    <FolioHead title="个人中心" scene="lake" />
    <div class="profile-layout">
      <section class="account">
        <header>
          <userAvatar />
          <div>
            <h2>{{ state.user.userName }}</h2>
            <span>登录账号</span>
          </div>
        </header>
        <dl>
          <div><dt>手机号码</dt><dd>{{ state.user.phonenumber || '—' }}</dd></div>
          <div><dt>用户邮箱</dt><dd>{{ state.user.email || '—' }}</dd></div>
          <div>
            <dt>所属部门</dt>
            <dd v-if="state.user.dept">{{ [state.user.dept.deptName, state.postGroup].filter(Boolean).join(' / ') || '—' }}</dd>
            <dd v-else>—</dd>
          </div>
          <div><dt>所属角色</dt><dd>{{ state.roleGroup || '—' }}</dd></div>
          <div><dt>创建日期</dt><dd>{{ state.user.createTime || '—' }}</dd></div>
        </dl>
      </section>
      <el-tabs v-model="activeTab" class="settings">
        <el-tab-pane label="基本资料" name="userinfo">
          <userInfo :user="state.user" />
        </el-tab-pane>
        <el-tab-pane label="修改密码" name="resetPwd">
          <resetPwd />
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup name="Profile">
import FolioHead from '@/components/FolioHead/index.vue'
import userAvatar from "./userAvatar"
import userInfo from "./userInfo"
import resetPwd from "./resetPwd"
import { getUserProfile } from "@/api/system/user"

const activeTab = ref("userinfo")
const state = reactive({
  user: {},
  roleGroup: '',
  postGroup: ''
})

function getUser() {
  getUserProfile().then(response => {
    state.user = response.data
    state.roleGroup = response.roleGroup
    state.postGroup = response.postGroup
  })
}

getUser()
</script>

<style scoped>
.profile-layout {
  display: grid;
  grid-template-columns: minmax(270px, 36%) minmax(0, 1fr);
  gap: clamp(32px, 6cqi, 90px);
  padding-block: 34px;
}
.account header { display: flex; align-items: center; gap: 18px; }
.account h2 {
  margin: 0 0 4px;
  font: 700 24px/1.4 var(--serif);
  overflow-wrap: anywhere;
}
.account header span, dt { color: var(--secondary); font-size: 13px; }
dl { margin: 24px 0 0; }
dl > div {
  display: flex;
  align-items: baseline;
  gap: 18px;
  padding: 14px 0;
  line-height: 1.6;
  border-bottom: 1px solid var(--rule);
}
dt { flex: none; font-weight: 400; }
dd { margin: 0 0 0 auto; min-width: 0; text-align: right; overflow-wrap: anywhere; }
.settings { min-width: 0; max-width: 720px; width: 100%; }
.settings :deep(.el-tabs__item) {
  height: 46px;
  font: 700 19px/1.5 var(--serif);
  letter-spacing: .04em;
}
.settings :deep(.el-form) { padding-top: 16px; max-width: 560px; }
.settings :deep(.el-form-item) { margin-bottom: 26px; }
.settings :deep(.el-form-item__label) { justify-content: flex-start; color: var(--secondary); }
@container (max-width: 710px) {
  .profile-layout { grid-template-columns: minmax(0, 1fr); gap: 20px; padding-block: 20px; }
  dl { margin-top: 12px; }
  dl > div { padding-block: 10px; }
}
</style>
