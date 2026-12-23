<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { RefreshCw } from 'lucide-vue-next'
import { api, fail } from './api'
import type { AccessOptions, Permission } from './admin'

const data = ref<AccessOptions>(), selected = ref<Permission[]>([])
const busy = ref(false), editing = ref(false)
const priority: Permission[] = ['VENUE_VIEW','VENUE_OPEN','VENUE_CHECKIN','VENUE_SCHEDULE','VENUE_PRICE','VENUE_MAINTAIN','ORDER_VIEW','ORDER_CHECKIN','FINANCE_VIEW']
const options = computed(() => data.value?.permissions.filter(p => p.type==='VENUE').sort((a,b) => priority.indexOf(a.code)-priority.indexOf(b.code)) ?? [])
const dependencies: Partial<Record<Permission,Permission>> = {VENUE_OPEN:'VENUE_VIEW', VENUE_CHECKIN:'VENUE_VIEW', VENUE_PRICE:'VENUE_VIEW', VENUE_MAINTAIN:'VENUE_VIEW', VENUE_SCHEDULE:'VENUE_VIEW', ORDER_CHECKIN:'ORDER_VIEW', FINANCE_VIEW:'ORDER_VIEW'}

async function load() {
  busy.value = true
  try { data.value = await api<AccessOptions>('/admin/roles') }
  catch (e) { fail(e) } finally { busy.value = false }
}
onMounted(load)
function requires(code: Permission) {
  const parent = dependencies[code]
  return !!parent && !selected.value.includes(parent)
}
function toggle(code: Permission) {
  if (selected.value.includes(code)) {
    selected.value = selected.value.filter(c => c!==code && dependencies[c]!==code)
  } else selected.value.push(code)
}
async function save() {
  if (busy.value) return
  busy.value = true
  try {
    await api('/admin/roles/VENUE_MANAGER/permissions', {permissions:selected.value}, 'PUT')
    editing.value = false
    ElMessage.success('场馆管理员权限已更新')
    await load()
  } catch (e) { fail(e) } finally { busy.value = false }
}
</script>

<template>
  <section class="admin-content roles">
    <div class="heading">
      <h1>账号与权限</h1>
      <button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button>
    </div>
    <slot/>
    <div v-if="data" class="admin-list">
      <article v-for="role in data.roles" :key="role.code" class="row">
        <div class="details">
          <h3>{{role.name}}</h3>
          <p>{{role.code==='ADMIN'?'全校范围':role.code==='STUDENT'?'仅本人数据':'仅限负责场地'}}</p>
          <div class="grants">
            <span v-for="perm in data.permissions.filter(p=>role.permissions.includes(p.code))" :key="perm.code">{{perm.name}}</span>
            <small v-if="!role.permissions.length">暂未授予功能权限</small>
          </div>
        </div>
        <button v-if="role.code==='VENUE_MANAGER'" class="outline" @click="selected=[...role.permissions]; editing=true">配置权限</button>
        <small v-else>固定权限</small>
      </article>
    </div>
    <div v-else class="empty">{{busy?'加载中…':'权限加载失败，请刷新重试'}}</div>
    <ElDialog v-model="editing" class="dialog" title="场馆管理员权限" width="460px" align-center
              :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
      <p>修改将对所有场馆管理员生效。每个人负责的场地可在「管理人员」中单独设置。</p>
      <label v-for="item in options" :key="item.code" :class="{dependent:dependencies[item.code]}">
        <input type="checkbox" :disabled="requires(item.code) || busy" :checked="selected.includes(item.code)" @change="toggle(item.code)">
        {{item.name}}
      </label>
      <button class="primary wide" :disabled="busy" @click="save">保存权限</button>
    </ElDialog>
  </section>
</template>

<style scoped>
.grants { display:flex; gap:8px; flex-wrap:wrap; margin-top:12px; }
.grants span { background:var(--soft); font-size:13px; padding:5px 9px; border-radius:6px; }
label { display:flex; gap:8px; align-items:center; padding:8px 0; }
input { width:17px; height:17px; accent-color:var(--action); }
label:has(:disabled) { color:var(--muted); }
.dependent { margin-left:22px; }
@media(max-width:740px) {
  .roles .row { grid-template-columns:1fr; }
  .roles .row button { justify-self:start; }
}
</style>
