<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDialog, ElMessage } from 'element-plus'
import { ArrowRight, LockKeyhole } from 'lucide-vue-next'
import { useSession, api, fail } from './api'
import ContactCode from './ContactCode.vue'

const session = useSession(), router = useRouter()
const registering = ref(false), hint = ref(''), account = ref<HTMLInputElement>()
const busy = ref(false), username = ref(''), password = ref('')
const contact = ref(''), code = ref(''), confirmed = ref(false)
const blank = {username:'',realName:'',studentNo:'',college:'',grade:''}
const profile = reactive({...blank})
const title = computed(()=>session.profileRequired ? '完善个人信息' : registering.value ? '注册学生账号' : '登录跃动校园')
const samples = [{id:'student', label:'学生'}, {id:'admin', label:'系统管理员'}, {id:'manager', label:'场馆管理员'}]

watch(() => session.auth, auth => {
  password.value = username.value = contact.value = code.value = ''
  Object.assign(profile,blank)
  confirmed.value = false
  if (!auth) return
  registering.value = auth.registering
  hint.value = auth.hint
}, { immediate:true })

function toggle() {
  registering.value = !registering.value
  password.value = code.value = contact.value = ''
  nextTick(() => account.value?.focus())
}

async function submit() {
  if (busy.value || !session.auth) return
  busy.value = true
  const { next } = session.auth
  try {
    if (session.profileRequired) {
      if (!confirmed.value) return
      await api('/auth/profile',profile)
      await session.refresh()
      ElMessage.success('资料已保存，欢迎加入跃动校园')
    } else {
      if (registering.value) {
        await api('/auth/register', {contact:contact.value,code:code.value,password:password.value})
        username.value = contact.value
        registering.value = false
        ElMessage.success('注册成功，请完善个人信息')
      }
      await api('/auth/login', new URLSearchParams({username: username.value, password: password.value}))
      password.value = ''
      await session.refresh()
      if (session.profileRequired) {
        nextTick(() => account.value?.focus())
        return
      }
    }
    session.auth = null
    if (session.staff) await router.replace(next.startsWith('/admin/') ? next : '/admin/dashboard')
    else if (next && !next.startsWith('/admin')) await router.push(next)
  } catch (e) { fail(e) } finally { busy.value = false }
}

async function postpone() {
  busy.value=true
  try {
    await api('/auth/logout',{})
    await session.refresh()
    session.auth=null
    ElMessage.info('下次使用注册手机号或邮箱登录后可继续填写')
  } catch(e) { fail(e) } finally { busy.value=false }
}
</script>

<template>
  <ElDialog :model-value="!!session.auth" class="dialog auth-dialog" :width="session.profileRequired?'500px':'440px'"
    :title="title" align-center append-to-body destroy-on-close
    :close-on-click-modal="!busy && !session.profileRequired" :close-on-press-escape="!busy && !session.profileRequired"
    :show-close="!busy && !session.profileRequired"
    @update:model-value="session.auth=null" @opened="account?.focus()">
    <template #header="{ titleId }">
      <h2 :id="titleId"><img src="/mark.svg" alt="">{{title}}</h2>
    </template>
    <section class="auth-form">
      <div v-if="session.profileRequired || registering" class="signup-steps">
        <span :class="{current:!session.profileRequired}">1　验证账号</span><ArrowRight :size="15"/>
        <span :class="{current:session.profileRequired}">2　个人信息</span>
      </div>
      <form v-if="session.profileRequired" class="profile-form" autocomplete="off" @submit.prevent="submit">
        <p class="privacy"><LockKeyhole :size="17"/>平时仅显示用户名。仅在活动审核或场地预约管理中，有权处理该记录的管理员或老师可见真实姓名。</p>
        <label>用户名<input ref="account" v-model.trim="profile.username" required minlength="2" maxlength="24" placeholder="2–24 位中文、字母、数字或下划线，请勿用真名"></label>
        <label>真实姓名<input v-model.trim="profile.realName" required maxlength="32" placeholder="请填写学籍姓名"></label>
        <label>学号<input v-model.trim="profile.studentNo" required pattern="[a-zA-Z0-9]{4,24}" maxlength="24" placeholder="4–24 位字母或数字"></label>
        <label>学院<input v-model.trim="profile.college" required maxlength="80" placeholder="例如，计算机学院"></label>
        <label>年级<input v-model.trim="profile.grade" required maxlength="20" placeholder="例如，2026 级"></label>
        <label class="ack"><input type="checkbox" required v-model="confirmed">我已核对以上五项信息，确认提交后不可修改。</label>
        <button class="primary wide" :disabled="busy || !confirmed">确认并保存</button>
        <button type="button" class="switch" :disabled="busy" @click="postpone">退出登录，稍后填写</button>
      </form>
      <template v-else>
        <p v-if="!registering">{{hint}}</p>
        <form @submit.prevent="submit">
          <ContactCode v-if="registering" v-model:contact="contact" v-model:code="code" :busy="busy"/>
          <label v-else>账号<input v-model.trim="username" ref="account" autocomplete="username" required maxlength="254" placeholder="用户名、手机号或邮箱"></label>
          <label>密码<input type="password" v-model="password" required :autocomplete="registering?'new-password':'current-password'"
            :minlength="registering?8:undefined" :placeholder="registering?'设置登录密码，至少 8 位':'请输入密码'"></label>
          <button class="primary wide" :disabled="busy">{{ registering?'注册并继续':'登录' }} <ArrowRight :size="17"/></button>
        </form>
        <button class="switch" :disabled="busy" @click="toggle">{{ registering?'已有账号，返回登录':'还没有账号？注册学生账号' }}</button>
        <section v-if="!registering" class="samples">
          <small>体验账号 · 点击自动填入</small>
          <div><button v-for="a in samples" :disabled="busy" :key="a.id" @click="username=a.id;password='Sport123'">{{a.label}}</button></div>
        </section>
      </template>
    </section>
  </ElDialog>
</template>
