<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { ChevronDown, Plus, RefreshCw, Search } from 'lucide-vue-next'
import { api, fail, useSession } from './api'
import type { AdminUser } from './admin'
import StaffEditor from './StaffEditor.vue'

const props = defineProps<{staff: boolean}>()
const emit = defineEmits<{changed: []}>()
const session = useSession()
const keyword = ref(''), status = ref(''), search = ref('')
const items = ref<AdminUser[]>([]), total = ref(0), page = ref(1)
const size = 10
const pages = computed(() => Math.max(1, Math.ceil(total.value / size)))
const loading = ref(false), failed = ref(false), saving = ref(false)
const detail = ref<AdminUser>(), editing = ref<AdminUser>(), changing = ref<AdminUser>()
const editor = ref(false)
let sequence = 0

async function load(target = page.value): Promise<void> {
  const id = ++sequence
  loading.value = true
  failed.value = false
  const query = new URLSearchParams({
    group: props.staff ? 'staff' : 'students', keyword: search.value,
    status: status.value, page: String(target), size: String(size)
  })
  try {
    const data = await api<{items: AdminUser[]; total:number}>('/admin/users?' + query)
    if (id !== sequence) return
    total.value = data.total
    if (target > pages.value) return load(pages.value)
    items.value = data.items
    page.value = target
  } catch (e) {
    if (id === sequence) {
      failed.value = true
      fail(e)
    }
  } finally {
    if (id === sequence) loading.value = false
  }
}
onMounted(() => load())
function filter() {
  search.value = keyword.value.trim()
  load(1)
}
function edit(user?: AdminUser) {
  editing.value = user
  editor.value = true
}
function saved() {
  editor.value = false
  if (!editing.value) {
    status.value = keyword.value = search.value = ''
    page.value = 1
  }
  load()
  emit('changed')
}
interface Signup {id:number;title:string;startTime:string;revision:number}
const signups=ref<Signup[]>([])
async function release(item:Signup) {
  const target=changing.value
  if (!target || saving.value || target.status!=='DISABLED') return
  const reason=prompt('确认取消「'+target.username+'」的「'+item.title+'」报名并释放名额？请填写原因（学生可见，最多 200 字）')?.trim()
  if(!reason) return
  saving.value=true
  try {
    await api('/admin/users/'+target.id+'/signups/'+item.id+'/release',{revision:item.revision,reason},'PUT')
    signups.value=signups.value.filter(s=>s.id!==item.id)
    if(impact.value) impact.value.joined--
    ElMessage.success('已释放名额并通知学生')
  } catch(e) { fail(e) } finally { saving.value=false }
}
const impact=ref<{pending:number; confirmed:number; inProgress:number; joined:number; hosted:number}>()
async function preview(user:AdminUser) {
  if(saving.value) return
  saving.value=true
  try {
    impact.value=props.staff ? undefined : await api('/admin/users/'+user.id+'/impact')
    signups.value=!props.staff && user.status==='DISABLED' ? await api<Signup[]>('/admin/users/'+user.id+'/signups') : []
    changing.value=user
  } catch(e) { fail(e) } finally { saving.value=false }
}
async function changeStatus() {
  const target = changing.value
  if (!target || saving.value) return
  saving.value = true
  try {
    const status = target.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
    await api('/admin/users/' + target.id + '/status', {status}, 'PUT')
    ElMessage.success(status === 'ACTIVE' ? '账号已启用' : '账号已停用')
    changing.value = undefined
    await load()
    emit('changed')
  } catch (e) { fail(e) } finally { saving.value = false }
}
</script>

<template>
  <section class="admin-content people">
    <div class="heading">
      <h1>{{ staff ? '管理人员' : '学生管理' }}</h1>
      <button v-if="staff" class="primary" @click="edit()"><Plus :size="16"/>新增管理人员</button>
      <button v-else class="outline" :disabled="loading" @click="load()"><RefreshCw :size="16"/>刷新</button>
    </div>
    <form class="people-filter" @submit.prevent="filter">
      <label class="search"><Search :size="17"/>
        <input v-model="keyword" type="search" maxlength="64" :placeholder="staff ? '搜索用户名' : '搜索用户名或学号'"
               aria-label="搜索账号" @input="!keyword && filter()"/>
      </label>
      <label class="select">
        <select v-model="status" aria-label="账号状态" @change="filter">
          <option value="">全部状态</option><option value="ACTIVE">已启用</option><option value="DISABLED">已停用</option>
        </select><ChevronDown :size="15"/>
      </label>
      <button class="outline" type="submit" :disabled="loading">查询</button>
    </form>
    <div class="admin-list" :aria-busy="loading">
      <div v-if="failed" class="empty">加载失败<button @click="load()">重新加载</button></div>
      <div v-else-if="!items.length" class="empty">{{ loading ? '加载中…' : '没有符合条件的账号' }}</div>
      <template v-else>
        <article v-for="item in items" :key="item.id" class="row">
          <div class="details">
            <h3>{{item.username}}<span class="tag" :class="{closed:item.status==='DISABLED'}">{{item.status==='ACTIVE'?'已启用':'已停用'}}</span></h3>
            <p v-if="staff">{{item.role==='ADMIN'?'系统管理员 · 全校场地':'场馆管理员 · 负责 '+item.venueCount+' 块场地'}}</p>
            <p v-else>学号 {{item.studentNo}}<template v-if="item.college"> · {{item.college}} {{item.grade}}</template></p>
          </div>
          <div class="column"><small>注册日期</small>{{item.createdAt.slice(0,10)}}</div>
          <div v-if="item.id!==session.user?.id" class="people-actions">
            <button v-if="staff" class="outline" @click="edit(item)">设置权限</button>
            <button v-else class="outline" @click="detail=item">查看详情</button>
            <button class="outline" :disabled="saving" @click="preview(item)">{{item.status==='ACTIVE'?'停用':staff?'启用':'跟进 / 启用'}}</button>
          </div>
          <small v-else>当前账号</small>
        </article>
      </template>
    </div>
    <div v-if="!failed" class="pagination">
      <small>共 {{total}} 人</small>
      <button class="outline" :disabled="page===1 || loading" @click="load(page-1)">上一页</button>
      <span>{{page}} / {{pages}}</span>
      <button class="outline" :disabled="page>=pages || loading" @click="load(page+1)">下一页</button>
    </div>
    <ElDialog :model-value="!!detail" class="dialog" title="学生详情" width="430px" align-center @close="detail=undefined">
      <dl v-if="detail" class="profile-data">
        <dt>用户名</dt><dd>{{detail.username}}</dd>
        <dt>学号</dt><dd>{{detail.studentNo}}</dd>
        <dt>学院</dt><dd>{{detail.college || '未填写'}}</dd>
        <dt>年级</dt><dd>{{detail.grade || '未填写'}}</dd>
        <dt>注册时间</dt><dd>{{detail.createdAt.replace('T',' ')}}</dd>
        <dt>账号状态</dt><dd>{{detail.status==='ACTIVE'?'已启用':'已停用'}}</dd>
      </dl>
    </ElDialog>
    <ElDialog :model-value="!!changing" class="dialog" title="确认操作" width="420px" align-center
              :close-on-click-modal="!saving" :show-close="!saving" @close="changing=undefined">
      <template v-if="changing">
        <p v-if="changing.status==='ACTIVE'">停用「{{changing.username}}」后，现有会话将失效。历史订单和活动记录会保留。</p>
        <p v-else>启用「{{changing.username}}」后，该账号可重新登录。</p>
        <div v-if="impact">
          <p>待支付 {{impact.pending}} 单，未来已确认 {{impact.confirmed}} 单，进行中 {{impact.inProgress}} 单。</p>
          <p>未结束报名 {{impact.joined}} 项，主办活动（含待审）{{impact.hosted}} 项。</p>
          <p>停用期间仍保留时段和名额。由系统管理员核实，按原单办理取消和退款。核实后可单独释放未开始的活动名额。</p>
          <p v-for="s in signups" :key="s.id">{{s.title}} · {{s.startTime.slice(0,16).replace('T',' ')}}
            <button class="outline" :disabled="saving" @click="release(s)">取消该报名</button>
          </p>
          <RouterLink :to="{path:'/admin/orders',query:{keyword:changing.username}}">查看该学生订单</RouterLink>
        </div>
        <div class="people-actions">
          <button class="outline" :disabled="saving" @click="changing=undefined">取消</button>
          <button class="primary" :disabled="saving" @click="changeStatus">{{changing.status==='ACTIVE'?'确认停用':'确认启用'}}</button>
        </div>
      </template>
    </ElDialog>
    <StaffEditor v-if="editor" :user="editing" @cancel="editor=false" @saved="saved"/>
  </section>
</template>

<style scoped>
.people-filter, .people-actions, .pagination { display:flex; align-items:center; gap:10px; }
.people-filter { margin:0 0 18px; flex-wrap:wrap; }
.people-filter .search { display:flex; align-items:center; width:min(310px,100%); }
.people-filter .select { display:flex; align-items:center; }
.pagination, .people-actions { justify-content:flex-end; }
.pagination { font-size:14px; margin-top:18px; }
.pagination small { margin-right:auto; }
.profile-data { display:grid; grid-template-columns:80px 1fr; gap:15px; }
.profile-data dt { color:var(--muted); }
.profile-data dd { margin:0; }
@media(max-width:740px) {
  .people .admin-list .row { grid-template-columns:1fr auto; }
  .people .admin-list .column { grid-column:1; }
  .people button { padding:0 10px; }
  .people-filter .search { width:100%; }
  .people-actions, .pagination { gap:6px; }
}
</style>
