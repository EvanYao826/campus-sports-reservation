<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { RefreshCw } from 'lucide-vue-next'
import { api, fail, hour, statusLabel, useSession, yuan, type Order, type Venue } from './api'
const session=useSession()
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
  <div class="heading"><h2>管理后台</h2><button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button></div>
  <p>{{session.user?.role==='ADMIN'?'系统管理员 · 全校场地':'场馆管理员 · 仅限负责场地'}}　{{venues.length}} 个场地 · {{orders.length}} 笔预约</p>
  <div class="categories"><button v-for="t in ['场地管理','预约订单']" :key="t" :class="{active:tab===t}" @click="tab=t">{{t}}</button></div>
  <template v-if="tab==='场地管理'">
    <article class="row" v-for="v in venues" :key="v.id">
      <img :src="'/images/'+v.image+'.webp'" alt="">
      <div class="details"><h3>{{v.name}}<span class="tag">{{v.status==='OPEN'?'开放中':'暂停预约'}}</span></h3>
        <p>{{v.location}}</p><p>{{v.opens.slice(0,5)}} – {{v.closes.slice(0,5)}}　{{yuan(v.price)}}{{v.price?' / 小时':''}}</p></div>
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
</template>
