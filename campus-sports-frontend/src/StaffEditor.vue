<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { api, fail } from './api'
import type { AccessOptions, AdminUser } from './admin'

const props = defineProps<{user?: AdminUser}>()
const emit = defineEmits<{cancel: []; saved: []}>()
const username = ref(props.user?.username ?? ''), password = ref('')
const role = ref(props.user?.role ?? 'VENUE_MANAGER')
const venues = ref<AccessOptions['venues']>([]), selected = ref<number[]>([])
const busy = ref(false), ready = ref(false), error = ref('')

onMounted(async () => {
  try {
    const [options, ids] = await Promise.all([
      api<AccessOptions>('/admin/roles'),
      props.user ? api<number[]>('/admin/users/' + props.user.id + '/venues') : []
    ])
    venues.value = options.venues
    selected.value = ids
    ready.value = true
  } catch (e) {
    fail(e)
    emit('cancel')
  }
})

async function save() {
  if (!ready.value || busy.value) return
  error.value = ''
  busy.value = true
  const access = {role:role.value, venueIds:role.value==='ADMIN' ? [] : selected.value}
  try {
    if (props.user) {
      await api('/admin/users/'+props.user.id+'/access', access, 'PUT')
    } else {
      await api('/admin/users/staff', {...access,username:username.value.trim(),password:password.value})
    }
    ElMessage.success(props.user ? '权限已更新' : '管理人员已创建')
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error && !(e instanceof TypeError) ? e.message : '保存失败，请稍后重试'
  } finally { busy.value = false }
}
</script>

<template>
  <ElDialog :model-value="true" class="dialog" :title="user?'设置管理权限':'新增管理人员'" width="480px" align-center
            :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" @close="emit('cancel')">
    <form class="auth-form" @submit.prevent="save">
      <label>用户名<input v-model="username" required maxlength="24" autocomplete="off" :disabled="!!user" placeholder="2–24 位，不能为纯数字"></label>
      <label v-if="!user">登录密码<input v-model="password" type="password" autocomplete="new-password" required minlength="8" placeholder="至少 8 位，不超过 72 字节"></label>
      <label>后台角色
        <select v-model="role">
          <option value="VENUE_MANAGER">场馆管理员</option>
          <option value="ADMIN">系统管理员</option>
        </select>
      </label>
      <p v-if="role==='ADMIN'">系统管理员可管理全校场地、账号与权限。</p>
      <template v-else>
        <h4>负责场地</h4>
        <div v-if="ready" class="venues-choice">
          <label v-for="venue in venues" :key="venue.id">
            <input v-model="selected" type="checkbox" :value="venue.id">{{venue.name}}
          </label>
        </div>
        <p v-if="!selected.length">未选择场地时，该人员看不到任何场地和预约订单。</p>
      </template>
      <p v-if="user && user.role!==role">变更角色后，该账号需重新登录。</p>
      <p v-if="error" role="alert">{{error}}</p>
      <button class="primary wide" :disabled="!ready || busy">{{busy?'保存中…':user?'保存权限':'创建账号'}}</button>
    </form>
  </ElDialog>
</template>

<style scoped>
h4 { margin-top:18px; }
.venues-choice { max-height:200px; overflow:auto; padding-bottom:4px; }
.venues-choice label { display:flex; align-items:center; gap:10px; font-weight:400; }
.venues-choice input { width:17px; height:17px; padding:0; margin:0; accent-color:var(--action); }
[role="alert"] { color:var(--el-color-error); }
</style>
