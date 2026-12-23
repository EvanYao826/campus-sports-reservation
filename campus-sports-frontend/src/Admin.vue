<script setup lang="ts">
import { computed, defineAsyncComponent, ref, watch } from 'vue'
import { Building2, CalendarDays, Wallet, ShieldCheck, ClipboardCheck, LayoutDashboard,
  Users, Wrench, Megaphone } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import AdminVenues from './AdminVenues.vue'
import ActivityReview from './ActivityReview.vue'
import AdminTabs from './AdminTabs.vue'
import AdminUsers from './AdminUsers.vue'
import AdminRoles from './AdminRoles.vue'
import type { Overview, Permission, ReportFilter } from './admin'
import { api, fail, useSession, type Venue } from './api'

const AdminAnnouncements = defineAsyncComponent(() => import('./AdminAnnouncements.vue'))
const AdminMaintenance = defineAsyncComponent(() => import('./AdminMaintenance.vue'))
const AdminOrders = defineAsyncComponent(() => import('./AdminOrders.vue'))
const AdminDashboard = defineAsyncComponent(() => import('./AdminDashboard.vue'))
const filter = ref<ReportFilter>({days:7})
const session = useSession(), route = useRoute(), router = useRouter()
const venues = ref<Venue[]>([])
const busy = ref(false), failed = ref(false), overview = ref<Overview>()
const can = (code: Permission) => overview.value?.permissions.includes(code)
const menu = computed(() => {
  const accounts = [
    {path:'/admin/students', name:'学生管理', visible:can('USER_MANAGE')},
    {path:'/admin/staff', name:'管理人员', visible:can('USER_MANAGE')},
    {path:'/admin/roles', name:'角色权限', visible:can('ROLE_MANAGE')}
  ].filter(tab => tab.visible)
  const finance = [
    {path:'/admin/payments', name:'支付记录'},
    {path:'/admin/refunds', name:'退款记录'}
  ]
  return [
    {path:'/admin/dashboard', name:'工作台', icon:LayoutDashboard, visible:true},
    {path:'/admin/venues', name:'场地管理', icon:Building2, visible:can('VENUE_VIEW')},
    {path:'/admin/maintenance', name:'场地维护', icon:Wrench, visible:can('VENUE_MAINTAIN')},
    {path:'/admin/orders', name:'预约订单', icon:CalendarDays, visible:can('ORDER_VIEW')},
    {path:finance[0].path, name:'财务流水', icon:Wallet, tabs:finance, visible:can('ORDER_VIEW') && can('FINANCE_VIEW')},
    {path:'/admin/activities', name:'活动审核', icon:ClipboardCheck, visible:can('ACTIVITY_REVIEW'), count:overview.value?.pendingActivities},
    {path:'/admin/announcements', name:'公告管理', icon:Megaphone, visible:session.user?.role==='ADMIN'},
    {path:accounts[0]?.path, name:'账号与权限', icon:Users, tabs:accounts, visible:accounts.length>0}
  ].filter(item => item.visible)
})
const active = computed(() => menu.value.find(item => item.tabs
  ? item.tabs.some(tab => tab.path===route.path) : item.path===route.path))

let sequence = 0
async function load(next=filter.value) {
  const id = ++sequence
  busy.value = true
  failed.value = false
  try {
    const params=new URLSearchParams()
    for(const [key,value] of Object.entries(next)) if(value) params.set(key,String(value))
    const period = route.path === '/admin/dashboard' ? '?'+params : ''
    const data = await api<Overview>('/admin/overview'+period)
    if (id !== sequence) return
    if(period) filter.value=next
    overview.value = data
    if (!active.value) {
      await router.replace('/admin/dashboard')
      return
    }
    if (route.path === '/admin/venues') {
      const items = await api<Venue[]>('/admin/venues')
      if (id === sequence) venues.value = items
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
  if (route.path === '/admin/dashboard') overview.value = undefined
  venues.value = []
  load()
}, {immediate:true})

</script>
<template>
  <aside class="sidebar" :class="{expanded:menu.length>4}">
    <div class="eyebrow">管理后台</div>
    <nav aria-label="管理模块">
      <button v-for="item in menu" :key="item.path" :class="{active: active===item}"
              :aria-pressed="active===item" @click="(active!==item || !item.tabs) && router.push(item.path)">
        <component :is="item.icon" :size="18"/>{{item.name}}
        <span v-if="item.count" class="review-count" :aria-label="item.count+' 项待审核'" :title="item.count+' 项待审核'">
          {{item.count>99?'99+':item.count}}
        </span>
      </button>
    </nav>
    <div class="scope">
      <ShieldCheck :size="20"/>
      <div>{{session.user?.role==='ADMIN'?'系统管理员':'场馆管理员'}}
        <small>{{session.user?.role==='ADMIN'?'全校场地':'仅限负责场地'}}</small>
      </div>
    </div>
  </aside>
  <section v-if="failed" class="admin-content empty">后台数据加载失败<button class="outline" @click="load({days:7})">重置并刷新</button></section>
  <section v-else-if="!overview || !active" class="admin-content empty">加载中…</section>
  <AdminDashboard v-else-if="route.path==='/admin/dashboard'" :overview="overview" :days="filter.days" :busy="busy"
                  @period="load" @refresh="load()"/>
  <AdminUsers v-else-if="route.path==='/admin/students' || route.path==='/admin/staff'"
              :key="route.path" :staff="route.path==='/admin/staff'" @changed="load()">
    <AdminTabs :group="active"/>
  </AdminUsers>
  <AdminRoles v-else-if="route.path==='/admin/roles'"><AdminTabs :group="active"/></AdminRoles>
  <ActivityReview v-else-if="route.path==='/admin/activities'" @pending-count="overview.pendingActivities=$event"/>
  <AdminAnnouncements v-else-if="route.path==='/admin/announcements'"/>
  <AdminVenues v-else-if="route.path==='/admin/venues'" :venues="venues" :permissions="overview.permissions" :busy="busy" @refresh="load()"/>
  <AdminMaintenance v-else-if="route.path==='/admin/maintenance'" @changed="load()"/>
  <AdminOrders v-else :key="route.fullPath" :overview="overview" @refresh="load()">
    <template #default="{query}"><AdminTabs :group="active" :query="query"/></template>
  </AdminOrders>
</template>

<style scoped>
.sidebar { overflow-y: auto; }
.review-count {
  margin-left:auto; min-width:19px; padding:0 5px; border-radius:12px; background:var(--action);
  color:white; font-size:12px; font-weight:600; line-height:19px; text-align:center;
}
@media (max-width: 970px) {
  .sidebar nav button { position:relative; }
  .sidebar .review-count { position:absolute; right:0; top:-5px; min-width:16px; line-height:16px; font-size:11px; }
  .sidebar nav { grid-auto-flow: row; grid-template-columns: repeat(auto-fit, minmax(106px, 1fr)); }
}
@media (max-width: 740px) {
  .sidebar nav { grid-template-columns: repeat(4, minmax(0, 1fr)); }
  .sidebar.expanded nav { gap:4px; }
  .sidebar nav button { justify-content: center; padding-inline: 3px; }
}
@media (max-width: 600px) {
  .sidebar nav button :deep(svg) { display:none; }
  .sidebar nav button { font-size:13px; padding-inline:0; min-height:40px; }
}
@media (max-width: 319px) {
  .sidebar.expanded nav { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
</style>
