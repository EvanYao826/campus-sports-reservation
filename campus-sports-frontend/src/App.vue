<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDialog } from 'element-plus'
import { BookOpen, ChevronDown, LogOut, UserRound } from 'lucide-vue-next'
import { useSession, api, fail } from './api'
import AuthDialog from './AuthDialog.vue'

const session = useSession(), router = useRouter(), route = useRoute()
const adminPage = computed(() => route.meta.staff && session.staff)
const menu = ref(false), rules = ref(false)
watch(() => session.expired, async expired => {
  if (!expired || session.auth) return
  const next = route.fullPath
  if (route.meta.staff || route.meta.student || route.query.scope) {
    await router.replace(route.path.startsWith('/activities') ? '/activities' : '/')
  }
  session.prompt('登录已过期，请重新登录', next)
})
function retry() { window.location.reload() }
async function logout() {
  try {
    await api('/auth/logout',{})
    session.user=null
    menu.value=false
    await router.replace('/')
    await session.refresh()
  } catch(e) { fail(e) }
}
</script>

<template>
  <div v-if="!adminPage" class="ambient" aria-hidden="true">
    <span v-for="n in 6" :key="n"></span>
  </div>
  <header class="topbar" :class="{ 'admin-bar': adminPage }"><div class="wrap header">
    <RouterLink class="brand" to="/"><img src="/mark.svg" alt="">跃动校园</RouterLink>
    <nav aria-label="主导航">
      <RouterLink to="/">场地预约</RouterLink>
      <RouterLink v-if="!session.staff" to="/activities" :class="{current: route.path==='/activities/new'}">活动中心</RouterLink>
      <RouterLink v-if="session.staff" to="/admin" :class="{current: adminPage}">管理后台</RouterLink>
      <RouterLink v-else to="/orders">我的预约</RouterLink>
      <button @click="rules=true">预约须知</button>
    </nav>
    <div class="account" @keydown.esc="menu=false">
      <template v-if="session.user">
        <button class="user" :aria-expanded="menu" @click="menu=!menu"><i aria-hidden="true">{{ session.user.username[0] }}</i><span>{{ session.user.username }}</span><ChevronDown :size="15"/></button>
        <div v-if="menu" class="shade" @click="menu=false"></div>
        <div v-if="menu" class="dropdown"><small>{{session.user.role==='STUDENT'?'学生':session.user.role==='ADMIN'?'系统管理员':'场馆管理员'}}</small><button @click="logout"><LogOut :size="16"/>退出登录</button></div>
      </template>
      <template v-else>
        <button class="ghost" @click="session.prompt(undefined,'',true)">注册</button>
        <button class="primary" @click="session.prompt()"><UserRound :size="16"/>登录</button>
      </template>
    </div>
  </div></header>
  <main v-if="session.offline" class="empty">服务暂时不可用 <button class="outline" @click="retry">重试</button></main>
  <main v-else-if="session.ready" :class="adminPage ? 'admin-shell' : 'wrap'">
    <RouterView v-slot="{ Component }">
      <component :is="Component" v-on="route.path==='/' ? { rules: () => rules=true } : {}" />
    </RouterView>
  </main>
  <ElDialog v-model="rules" title="预约须知" width="480px" class="dialog" align-center>
    <div class="rules"><p><BookOpen :size="18"/>校园体育场地使用规则</p>
    <b>01　预约时间</b><p>开放今天至第七天的场地，每半小时一个起点。单次预约 1–2 小时，同场相邻预约合计不超过 2 小时。</p>
    <b>02　支付与占位</b><p>免费场地提交即生效。收费场地请在 10 分钟内且在开场前完成模拟支付，逾期自动释放。演示不会扣款。</p>
    <b>03　取消预约</b><p>未付款可随时取消。已确认预约须至少提前 2 小时取消，已付款项全额模拟退回。</p></div>
  </ElDialog>
  <AuthDialog/>
</template>
