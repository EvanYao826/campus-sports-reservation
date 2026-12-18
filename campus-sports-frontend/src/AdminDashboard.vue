<script setup lang="ts">
import { computed } from 'vue'
import { ArrowRight, RefreshCw } from 'lucide-vue-next'
import type { Overview } from './admin'

const props = defineProps<{ overview: Overview; busy: boolean }>()
defineEmits<{ refresh: [] }>()
const cards = computed(() => {
  const data = props.overview
  return [
    {name:'开放场地', count:data.openVenues, hint:'共 ' + data.venueCount + ' 块场地', path:'/admin/venues'},
    {name:'今日已预约', count:data.todayConfirmed, hint:'按场地使用日期统计', path:'/admin/orders'},
    {name:'待支付', count:data.pendingPayments, hint:'仅统计未超时的预约', path:'/admin/orders'},
    {name:'待审核活动', count:data.pendingActivities, hint:'查看活动申报', path:'/admin/activities'},
    {name:'已启用学生', count:data.students, hint:'查看学生账号', path:'/admin/students'},
    {name:'已启用管理人员', count:data.staff, hint:'分配角色与负责场地', path:'/admin/staff'}
  ].filter(item => item.count != null)
})
</script>

<template>
  <section class="admin-content">
    <div class="heading">
      <h1>工作台</h1>
      <button class="outline" :disabled="busy" @click="$emit('refresh')"><RefreshCw :size="16"/>刷新</button>
    </div>
    <div v-if="cards.length" class="metrics">
      <RouterLink v-for="card in cards" :key="card.name" :to="card.path" class="admin-list">
        <h3>{{card.name}}<ArrowRight :size="17"/></h3>
        <strong>{{card.count}}</strong>
        <small>{{card.hint}}</small>
      </RouterLink>
    </div>
    <div v-else class="empty">暂无可用功能，请联系系统管理员授权。</div>
    <p v-if="overview.staff == null && overview.venueCount === 0">尚未分配负责场地，请联系系统管理员。</p>
  </section>
</template>

<style scoped>
.metrics { display:grid; gap:16px; grid-template-columns:repeat(3,minmax(0,1fr)); margin-bottom:18px; }
.metrics a { padding:22px; }
.metrics a:hover { border-color:var(--accent); }
.metrics h3 { display:flex; align-items:center; justify-content:space-between; font-size:16px; }
.metrics svg { color:var(--muted); }
.metrics strong { display:block; margin:18px 0 8px; font-size:32px; font-variant-numeric:tabular-nums; }
@media(max-width:740px) {
  .metrics { grid-template-columns:repeat(2,minmax(0,1fr)); gap:10px; }
  .metrics a { padding:14px; }
  .metrics h3 { font-size:14px; }
  .metrics strong { margin:12px 0 5px; font-size:26px; }
}
</style>
