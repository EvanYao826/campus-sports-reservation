<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDialog, ElMessage } from 'element-plus'
import { BookOpen, ChevronDown, LogOut, UserRound } from 'lucide-vue-next'
import { useSession, api, fail } from './api'
import AuthDialog from './AuthDialog.vue'

const session = useSession(), router = useRouter(), route = useRoute()
const adminPage = computed(() => route.meta.staff && session.staff)
const menu = ref(false), rules = ref(false)
watch([() => session.user?.id, () => route.path], ([id,path], _, onCleanup) => {
  if (session.user?.role !== 'STUDENT') { session.unread = 0; return }
  if (path === '/notices') return
  let current = true
  let loading = false
  async function refreshUnread() {
    if (document.hidden || loading) return
    loading = true
    try {
      const unread = await api<number>('/notices/unread')
      if (current && id === session.user?.id) session.unread = unread
    } catch { /* 计数失败不打断预约 */ }
    finally { loading = false }
  }
  refreshUnread()
  window.addEventListener('focus',refreshUnread)
  const timer = setInterval(refreshUnread, 30000)
  onCleanup(() => {
    current = false
    clearInterval(timer)
    window.removeEventListener('focus',refreshUnread)
  })
}, {immediate:true})
watch(() => session.adminPortal, () => {
  menu.value = rules.value = passwordDialog.value = false
})
watch(() => session.expired, async expired => {
  if (!expired || session.auth) return
  const next = route.fullPath
  menu.value = false
  if (session.adminPortal) {
    if (!route.meta.guest) await router.replace({path:'/admin/login', query:{next}})
    return
  }
  if (route.meta.student || route.query.scope) {
    await router.replace(route.path.startsWith('/activities') ? '/activities' : '/')
  }
  session.prompt('登录已过期，请重新登录', next)
})
const passwordDialog=ref(false), saving=ref(false)
const current=ref(''), replacement=ref(''), repeated=ref('')
async function changePassword() {
  if (saving.value) return
  if (replacement.value!==repeated.value) return ElMessage.warning('两次新密码输入不一致')
  saving.value=true
  try {
    await api('/auth/password',{current:current.value,replacement:replacement.value},'PUT')
    passwordDialog.value=false
    session.user=null
    await router.replace('/')
    await session.refresh()
    session.prompt('密码已修改，请使用新密码登录')
  } catch(e) { fail(e) } finally { saving.value=false }
}
function retry() { window.location.reload() }
async function logout() {
  try {
    await api('/auth/logout',{})
    session.user=null
    menu.value=false
    await router.replace(session.adminPortal ? '/admin/login' : '/')
    await session.refresh()
  } catch(e) { fail(e) }
}
</script>

<template>
  <header v-if="route.matched.length" class="topbar" :class="{ 'admin-bar': session.adminPortal }"><div class="wrap header">
    <RouterLink class="brand" :to="session.adminPortal ? '/admin/dashboard' : '/'"><img src="/mark.svg" alt="">跃动校园</RouterLink>
    <nav v-if="!session.adminPortal" aria-label="主导航">
      <RouterLink to="/">场地预约</RouterLink>
      <RouterLink to="/activities" :class="{current: route.path==='/activities/new'}">活动中心</RouterLink>
      <RouterLink to="/orders">我的预约</RouterLink>
      <RouterLink v-if="session.user?.role==='STUDENT'" to="/notices">消息<span v-if="session.unread" class="unread">{{session.unread}}</span></RouterLink>
    </nav>
    <div class="account" @keydown.esc="menu=false">
      <template v-if="session.user">
        <button class="user" :aria-expanded="menu" @click="menu=!menu"><i aria-hidden="true">{{ session.user.username[0] }}</i><span>{{ session.user.username }}</span><ChevronDown :size="15"/></button>
        <div v-if="menu" class="shade" @click="menu=false"></div>
        <div v-if="menu" class="dropdown"><small>{{session.user.role==='STUDENT'?'学生':session.user.role==='ADMIN'?'系统管理员':'场馆管理员'}}</small>
          <button v-if="!session.adminPortal" @click="menu=false;passwordDialog=true">修改密码</button>
          <button @click="logout"><LogOut :size="16"/>退出登录</button></div>
      </template>
      <RouterLink v-else-if="session.adminPortal" to="/" class="ghost">返回学生端</RouterLink>
      <template v-else>
        <button class="ghost" :disabled="!session.ready" @click="session.prompt(undefined,'',true)">注册</button>
        <button class="primary" :disabled="!session.ready" @click="session.prompt()"><UserRound :size="16"/>登录</button>
      </template>
    </div>
  </div></header>
  <main v-if="session.offline" class="empty">服务暂时不可用 <button class="outline" @click="retry">重试</button></main>
  <main v-else-if="session.ready && !!route.meta.staff === session.adminPortal" :class="adminPage ? 'admin-shell' : 'wrap'">
    <RouterView v-slot="{ Component }">
      <component :is="Component" v-on="route.path==='/' ? { rules: () => rules=true } : {}" />
    </RouterView>
  </main>
  <ElDialog v-model="rules" title="预约须知" width="480px" class="dialog" align-center>
    <div class="rules"><p><BookOpen :size="18"/>校园体育场地使用规则</p>
    <b>01　预约时间</b><p>每半小时一个起点。可预约日期和时长以各场地为准，同场相邻预约合并计算连续时长。</p>
    <b>02　支付与占位</b><p>免费场地提交即生效。收费场地请在订单倒计时结束前完成模拟支付，逾期自动释放。演示不会扣款。</p>
    <b>03　取消预约</b><p>未付款可随时取消。已确认预约按下单时的场地规则提前取消，已付款项全额模拟退回。</p>
    <b>04　到场签到</b><p>开场前 15 分钟至开场后 15 分钟内，请在场地范围内定位签到一次。签到后不可取消。错过截止时间请在场次结束前联系工作人员补签。</p></div>
  </ElDialog>
  <ElDialog v-model="passwordDialog" title="修改密码" width="420px" class="dialog" align-center
    :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving" @closed="current=replacement=repeated=''">
    <form class="light-form" @submit.prevent="changePassword">
      <label>原密码<input type="password" v-model="current" autocomplete="current-password" required></label>
      <label>新密码<input type="password" v-model="replacement" autocomplete="new-password" required minlength="8"></label>
      <label>确认新密码<input type="password" v-model="repeated" autocomplete="new-password" required minlength="8"></label>
      <p>新密码至少 8 位，最多 72 字节。修改后所有设备都需要重新登录。</p>
      <button class="primary wide" :disabled="saving">确认修改</button>
    </form>
  </ElDialog>
  <AuthDialog v-if="!session.adminPortal"/>
</template>

<style scoped>
.unread { padding:2px 5px; margin-left:4px; border-radius:10px; background:var(--action); color:white; font-size:11px; }
</style>
