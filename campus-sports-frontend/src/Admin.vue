<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Building2, CalendarDays, RefreshCw, ShieldCheck, ClipboardCheck, LayoutDashboard,
  GraduationCap, Contact, KeyRound } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import ActivityReview from './ActivityReview.vue'
import AdminDashboard from './AdminDashboard.vue'
import AdminUsers from './AdminUsers.vue'
import AdminRoles from './AdminRoles.vue'
import type { Overview, Permission } from './admin'
import { api, fail, hour, statusLabel, useSession, yuan, type Order, type Venue } from './api'

const session = useSession(), route = useRoute(), router = useRouter()
const venues = ref<Venue[]>([]), orders = ref<Order[]>([])
const busy = ref(false), failed = ref(false), overview = ref<Overview>()
const can = (code: Permission) => overview.value?.permissions.includes(code)
const menu = computed(() => [
  {path:'/admin/dashboard', name:'工作台', icon:LayoutDashboard, visible:true},
  {path:'/admin/venues', name:'场地管理', icon:Building2, visible:can('VENUE_VIEW'), count:overview.value?.venueCount},
  {path:'/admin/orders', name:'预约订单', icon:CalendarDays, visible:can('ORDER_VIEW'), count:overview.value?.orderCount},
  {path:'/admin/activities', name:'活动审核', icon:ClipboardCheck, visible:can('ACTIVITY_REVIEW')},
  {path:'/admin/students', name:'学生管理', icon:GraduationCap, visible:can('USER_MANAGE')},
  {path:'/admin/staff', name:'管理人员', icon:Contact, visible:can('USER_MANAGE')},
  {path:'/admin/roles', name:'角色权限', icon:KeyRound, visible:can('ROLE_MANAGE')}
].filter(item => item.visible))
const active = computed(() => menu.value.find(item => item.path === route.path))

let sequence = 0
async function load() {
  const id = ++sequence
  busy.value = true
  failed.value = false
  try {
    const data = await api<Overview>('/admin/overview')
    if (id !== sequence) return
    overview.value = data
    if (!active.value) {
      await router.replace('/admin/dashboard')
      return
    }
    if (route.path === '/admin/venues') {
      const items = await api<Venue[]>('/admin/venues')
      if (id === sequence) venues.value = items
    } else if (route.path === '/admin/orders') {
      const items = await api<Order[]>('/admin/reservations')
      if (id === sequence) orders.value = items
    }
  } catch (e) {
    if (id === sequence) {
      failed.value = true
      fail(e)
    }
  } finally {
    if (id === sequence) busy.value = false
  }
}
watch(() => route.path, () => {
  venues.value = []
  orders.value = []
  load()
}, {immediate:true})

async function toggle(v:Venue){
  if(v.status==='OPEN'&&!confirm('暂停此场地的新预约？已有预约将保留。'))return
  busy.value=true
  try {
    await api('/admin/venues/'+v.id+'/opening',{open:v.status!=='OPEN'},'PUT')
    ElMessage.success('开放状态已更新')
    await load()
  } catch(e){fail(e)} finally{busy.value=false}
}
</script>
<template>
  <aside class="sidebar">
    <div class="eyebrow">管理后台</div>
    <nav aria-label="管理模块">
      <button v-for="item in menu" :key="item.path" :class="{active: route.path===item.path}"
              :aria-pressed="route.path===item.path" @click="router.push(item.path)">
        <component :is="item.icon" :size="18"/>{{item.name}}
        <span v-if="item.count != null">{{item.count}}</span>
      </button>
    </nav>
    <div class="scope">
      <ShieldCheck :size="20"/>
      <div>{{session.user?.role==='ADMIN'?'系统管理员':'场馆管理员'}}
        <small>{{session.user?.role==='ADMIN'?'全校场地':'仅限负责场地'}}</small>
      </div>
    </div>
  </aside>
  <section v-if="failed" class="admin-content empty">后台数据加载失败<button class="outline" @click="load">重新加载</button></section>
  <section v-else-if="!overview || !active" class="admin-content empty">加载中…</section>
  <AdminDashboard v-else-if="route.path==='/admin/dashboard'" :overview="overview" :busy="busy" @refresh="load"/>
  <AdminUsers v-else-if="route.path==='/admin/students' || route.path==='/admin/staff'"
              :key="route.path" :staff="route.path==='/admin/staff'" @changed="load"/>
  <AdminRoles v-else-if="route.path==='/admin/roles'"/>
  <ActivityReview v-else-if="route.path==='/admin/activities'"/>
  <section v-else class="admin-content">
    <div class="heading">
      <h1>{{active.name}}</h1>
      <button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button>
    </div>
    <div class="admin-list">
      <template v-if="route.path==='/admin/venues'">
        <div v-if="!venues.length" class="empty">{{busy?'加载中…':'暂无可管理的场地'}}</div>
        <article class="row" v-for="v in venues" :key="v.id">
          <img :src="'/images/'+v.image+'.webp'" alt="">
          <div class="details"><h3>{{v.name}}<span class="tag" :class="{closed:v.status!=='OPEN'}">{{v.status==='OPEN'?'开放中':'暂停预约'}}</span></h3>
            <p>{{v.location}}</p></div>
          <div class="column"><small>开放时间</small>{{v.opens.slice(0,5)}} – {{v.closes.slice(0,5)}}</div>
          <div class="column"><small>收费标准</small>{{yuan(v.price)}}{{v.price?' / 小时':''}}</div>
          <button class="outline" v-if="can('VENUE_OPEN')" @click="toggle(v)" :disabled="busy">{{v.status==='OPEN'?'暂停预约':'恢复预约'}}</button>
        </article>
      </template>
      <template v-else>
        <div class="empty" v-if="!orders.length">暂无预约订单</div>
        <article class="row" v-for="o in orders" :key="o.reservationNo">
          <div class="details"><h3>{{o.name}}<span class="tag" :class="o.status">{{statusLabel[o.status]}}</span></h3>
            <p>{{o.student}}　{{o.start.slice(0,10)}}　{{hour(o.start)}} – {{hour(o.endTime)}}</p>
            <small>预约号 {{o.reservationNo}}</small></div>
          <b v-if="o.amount!=null">{{yuan(o.amount)}} {{o.refundNo?'已退款':o.paymentStatus==='SUCCESS'?'已支付':''}}</b>
        </article>
      </template>
    </div>
  </section>
</template>

<style scoped>
.sidebar { overflow-y: auto; }
@media (max-width: 970px) {
  .sidebar nav { grid-auto-flow: row; grid-template-columns: repeat(auto-fit, minmax(106px, 1fr)); }
}
@media (max-width: 740px) {
  .sidebar nav { grid-template-columns: repeat(4, minmax(0, 1fr)); }
  .sidebar nav button { justify-content: center; padding-inline: 3px; }
}
@media (max-width: 470px) {
  .sidebar nav button :deep(svg) { display: none; }
}
</style>
