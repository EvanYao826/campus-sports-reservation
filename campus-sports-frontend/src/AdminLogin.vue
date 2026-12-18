<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, ShieldCheck } from 'lucide-vue-next'
import { useSession, api, fail } from './api'

const session = useSession(), route = useRoute(), router = useRouter()
const username = ref(''), password = ref(''), busy = ref(false)
const samples = [{id:'admin', label:'系统管理员'}, {id:'manager', label:'场馆管理员'}]

async function login() {
  if (busy.value) return
  busy.value = true
  try {
    await api('/auth/login', new URLSearchParams({username:username.value, password:password.value}))
    password.value = ''
    await session.refresh()
    const next = route.query.next
    const target = typeof next === 'string' && next.startsWith('/admin/') ? router.resolve(next) : null
    await router.replace(target?.meta.staff && !target.meta.guest ? target.fullPath : '/admin/dashboard')
  } catch (e) { fail(e) } finally { busy.value = false }
}
</script>

<template>
  <section class="admin-login">
    <div class="auth-form">
      <h1><ShieldCheck :size="28"/>管理后台登录</h1>
      <p>{{session.expired ? '登录已过期，请重新登录' : '请使用系统管理员或场馆管理员账号'}}</p>
      <form @submit.prevent="login">
        <label>管理账号<input v-model.trim="username" required maxlength="254" autocomplete="username" placeholder="请输入管理账号"></label>
        <label>密码<input v-model="password" required type="password" autocomplete="current-password" placeholder="请输入密码"></label>
        <button class="primary wide" :disabled="busy">登录<ArrowRight :size="17"/></button>
      </form>
      <div class="samples">
        <small>体验账号 · 点击自动填入</small>
        <div>
          <button v-for="a in samples" :key="a.id" :disabled="busy" @click="username=a.id;password='Sport123'">{{a.label}}</button>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.admin-login { display: grid; place-items: center; min-height: calc(100dvh - var(--header-height) - 100px); }
.auth-form {
  box-sizing: border-box;
  width: min(440px, 100%);
  padding: clamp(20px, 5vw, 36px);
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--panel);
  box-shadow: var(--surface-shadow);
}
h1 { display: flex; align-items: center; gap: 10px; font-size: 24px; }
h1 svg { color: var(--accent); }
p { margin: 10px 0 22px; font-size: 14px; }
.samples { margin-top: 24px; }
</style>
