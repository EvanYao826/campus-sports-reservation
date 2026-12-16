<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Building2, CalendarDays, RefreshCw, ShieldCheck, ClipboardCheck } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import ActivityReview from './ActivityReview.vue'
import { api, fail, hour, statusLabel, useSession, yuan, type Order, type Venue } from './api'
const session=useSession()
const route=useRoute(), router=useRouter()
const venues=ref<Venue[]>([]), orders=ref<Order[]>([]), busy=ref(false), tab=ref('场地管理')
async function load(){
  busy.value=true
  try {
    const [v,o]=await Promise.all([api<Venue[]>('/admin/venues'),api<Order[]>('/admin/reservations')])
    venues.value=v;orders.value=o
  } catch(e){fail(e)} finally{busy.value=false}
}
onMounted(load)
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
      <button v-for="t in ['场地管理','预约订单']" :key="t" :class="{active:!route.meta.admin && tab===t}" :aria-pressed="!route.meta.admin && tab===t" @click="tab=t;router.push('/admin')">
        <Building2 v-if="t==='场地管理'" :size="18"/><CalendarDays v-else :size="18"/>
        {{ t }} <span>{{ t==='场地管理' ? venues.length : orders.length }}</span>
      </button>
      <button v-if="session.user?.role==='ADMIN'" :class="{active:route.meta.admin}" :aria-pressed="!!route.meta.admin" @click="router.push('/admin/activities')">
        <ClipboardCheck :size="18"/>活动审核
      </button>
    </nav>
    <div class="scope">
      <ShieldCheck :size="20"/>
      <div>{{session.user?.role==='ADMIN'?'系统管理员':'场馆管理员'}}
        <small>{{session.user?.role==='ADMIN'?'全校场地':'仅限负责场地'}}</small>
      </div>
    </div>
  </aside>
  <ActivityReview v-if="route.meta.admin"/>
  <section v-else class="admin-content">
    <div class="heading">
      <div><div class="eyebrow">{{tab==='场地管理'?'VENUES':'RESERVATIONS'}}</div><h1>{{tab}}</h1></div>
      <button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button>
    </div>
    <div class="admin-list">
      <template v-if="tab==='场地管理'">
        <article class="row" v-for="v in venues" :key="v.id">
          <img :src="'/images/'+v.image+'.webp'" alt="">
          <div class="details"><h3>{{v.name}}<span class="tag" :class="{closed:v.status!=='OPEN'}">{{v.status==='OPEN'?'开放中':'暂停预约'}}</span></h3>
            <p>{{v.location}}</p></div>
          <div class="column"><small>开放时间</small>{{v.opens.slice(0,5)}} – {{v.closes.slice(0,5)}}</div>
          <div class="column"><small>收费标准</small>{{yuan(v.price)}}{{v.price?' / 小时':''}}</div>
          <button class="outline" v-if="session.user?.role==='ADMIN'" @click="toggle(v)" :disabled="busy">{{v.status==='OPEN'?'暂停预约':'恢复预约'}}</button>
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
