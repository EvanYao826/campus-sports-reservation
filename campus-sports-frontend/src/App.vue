<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDialog, ElMessage } from 'element-plus'
import { ArrowRight, BookOpen, ChevronDown, LogOut, UserRound, X } from 'lucide-vue-next'
import { useSession, api, fail } from './api'

const session = useSession(), router = useRouter(), route = useRoute()
const menu = ref(false), rules = ref(false), busy = ref(false), offline = ref(false)
const username = ref(''), password = ref(''), name = ref(''), studentNo = ref('')
const samples = [{id:'student', label:'学生'}, {id:'admin', label:'系统管理员'}, {id:'manager', label:'场馆管理员'}]
async function init() {
  try {
    await Promise.all([session.refresh(),router.isReady()])
    if (route.path === '/admin' && !session.staff || route.path === '/orders' && (!session.user || session.staff)) {
      const next = route.path
      await router.replace('/')
      if (!session.user) session.login(next)
    }
    offline.value = false
    session.ready = true
  } catch { offline.value = true }
}
onMounted(init)
watch(() => session.auth, () => { password.value=''; username.value=''; name.value=''; studentNo.value='' })
async function submit() {
  busy.value=true
  try {
    if (session.registering) {
      await api('/auth/register',{username:username.value,password:password.value,name:name.value,studentNo:studentNo.value})
      session.registering=false
      ElMessage.success('注册成功')
    }
    await api('/auth/login',new URLSearchParams({username:username.value,password:password.value}))
    await session.refresh()
    session.auth=false
    await router.replace(session.staff ? '/admin' : session.next==='/orders' ? '/orders' : '/')
  } catch(e) { fail(e) } finally { busy.value=false }
}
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
  <header><div class="wrap header">
    <RouterLink class="brand" to="/"><img src="/mark.svg" alt="">跃动校园</RouterLink>
    <nav>
      <RouterLink to="/">场地预约</RouterLink>
      <RouterLink v-if="session.staff" to="/admin">管理后台</RouterLink>
      <button v-else :class="{current: route.path==='/orders'}" @click="session.user ? router.push('/orders') : session.login('/orders')">我的预约</button>
      <button @click="rules=true">预约须知</button>
    </nav>
    <div class="account">
      <template v-if="session.user">
        <button class="user" @click="menu=!menu"><i>{{ session.user.name[0] }}</i>{{ session.user.name }}<ChevronDown :size="15"/></button>
        <div v-if="menu" class="shade" @click="menu=false"></div>
        <div v-if="menu" class="dropdown"><small>{{session.user.username}}</small><button @click="logout"><LogOut :size="16"/>退出登录</button></div>
      </template>
      <template v-else>
        <button class="ghost" @click="session.login('',true)">注册</button>
        <button class="primary" @click="session.login()"><UserRound :size="16"/>登录</button>
      </template>
    </div>
  </div></header>
  <main v-if="offline" class="empty">服务暂时不可用 <button class="primary" @click="init">重试</button></main>
  <main v-else-if="session.ready" class="wrap">
    <RouterView v-if="route.path==='/' || (route.path==='/admin' ? session.staff : session.user && !session.staff)" @rules="rules=true" />
    <div class="empty" v-else>此页面需要对应的账号权限。<RouterLink to="/">返回首页</RouterLink></div>
  </main>
  <ElDialog v-model="rules" title="预约须知" width="480px" class="dialog" align-center>
    <div class="rules"><p><BookOpen :size="18"/>校园体育场地使用规则</p>
    <b>01　预约时间</b><p>开放今天至第七天的场地，每半小时一个起点。单次预约 1–2 小时，同场相邻预约合计不超过 2 小时。</p>
    <b>02　支付与占位</b><p>免费场地提交即生效。收费场地请在 10 分钟内且在开场前完成模拟支付，逾期自动释放。演示不会扣款。</p>
    <b>03　取消预约</b><p>未付款可随时取消。已确认预约须至少提前 2 小时取消，已付款项全额模拟退回。</p></div>
  </ElDialog>
  <ElDialog v-model="session.auth" width="438px" class="dialog auth" :show-close="false" align-center destroy-on-close>
    <button aria-label="关闭" class="x" @click="session.auth=false"><X :size="21"/></button>
    <img width="44" src="/mark.svg" alt="">
    <h2>{{ session.registering ? '注册学生账号' : '登录跃动校园' }}</h2>
    <p>{{session.registering?'填写学生信息，开通场地预约服务':'学生和管理人员均可使用账号登录'}}</p>
    <form @submit.prevent="submit">
      <label>用户名<input v-model.trim="username" autocomplete="username" required maxlength="24" :placeholder="session.registering?'4–24 位字母、数字或下划线':'请输入用户名'"></label>
      <template v-if="session.registering">
        <label>姓名<input v-model.trim="name" required maxlength="32" placeholder="请输入姓名"></label>
        <label>学号<input v-model.trim="studentNo" required maxlength="24" placeholder="4–24 位字母或数字"></label>
      </template>
      <label>密码<input type="password" v-model="password" required :autocomplete="session.registering?'new-password':'current-password'" :placeholder="session.registering?'至少 8 位密码':'请输入密码'"></label>
      <button class="primary wide" :disabled="busy">{{ session.registering?'注册并登录':'登录' }} <ArrowRight :size="17"/></button>
    </form>
    <button class="switch" @click="session.registering=!session.registering">{{ session.registering?'已有账号，返回登录':'还没有账号？注册学生账号' }}</button>
    <section v-if="!session.registering" class="samples">
      <small>验收体验 · 点击填入账号</small>
      <div><button v-for="a in samples" :key="a.id" @click="username=a.id;password='Sport123'">{{a.label}}</button></div>
    </section>
  </ElDialog>
</template>
