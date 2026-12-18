<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { CalendarDays, RefreshCw, MapPin, Ticket } from 'lucide-vue-next'
import { type Order, api, fail, hour, localTime, statusLabel, useSession, yuan, venueImage } from './api'

const refundLabels:Record<string,string>={SUCCESS:'已全额退款',PENDING:'退款处理中',FAILED:'退款失败，待处理'}
function paymentHint(o:Order) {
  if (o.refundStatus) return refundLabels[o.refundStatus]
  if (o.paymentStatus==='SUCCESS') return o.status==='CANCELLED'?'已支付，不退款':'已支付'
  return o.status==='PENDING_PAYMENT'?'剩余 '+timeLeft(o):''
}
const session=useSession(), items=ref<Order[]>([]), tab=ref('全部'), chosen=ref<Order>()
const loading=ref(false), busy=ref(false), dialog=ref(false), failed=ref(false)
const now=ref(Date.now()), mode=ref<'pay'|'cancel'|'receipt'>('pay')
const visible=computed(()=>items.value.filter(o=>tab.value==='全部'||tab.value===statusLabel[o.status]))
function canCancel(o:Order) {
  const untilStart=localTime(o.start)-now.value-session.offset
  return untilStart>0 && untilStart>=o.cancelMinutes*60000
}
function timeLeft(o:Order){
  const seconds=Math.ceil((localTime(o.expireTime!)-now.value-session.offset)/1000)
  return seconds>0 ? Math.floor(seconds/60)+':'+String(seconds%60).padStart(2,'0') : '已到期'
}
async function load(){
  loading.value=true
  try {
    const [orders,clock]=await Promise.all([api<Order[]>('/reservations/my'),api<{now:string}>('/venues')])
    session.offset=localTime(clock.now)-Date.now()
    items.value=orders
    failed.value=false
    if(dialog.value && chosen.value) {
      chosen.value=orders.find(o=>o.reservationNo===chosen.value?.reservationNo)
      if(chosen.value?.status==='EXPIRED') dialog.value=false
    }
  } catch(e){failed.value=true;fail(e)} finally{loading.value=false}
}
onMounted(load)
const ticker=setInterval(()=>{
  now.value=Date.now()
  if(!loading.value&&!busy.value&&items.value.some(o=>o.status==='PENDING_PAYMENT'&&timeLeft(o)==='已到期')) load()
},1000)
onUnmounted(()=>clearInterval(ticker))
function open(o:Order,action:'pay'|'cancel'|'receipt'){
  chosen.value=o;mode.value=action;dialog.value=true
}
async function submit(success=true){
  const o=chosen.value!
  busy.value=true
  try {
    if(mode.value==='pay'){
      const res=await api<{status:string}>('/payments/mock',{reservationNo:o.reservationNo,paymentNo:o.paymentNo,success})
      if(res.status==='FAILED') ElMessage.warning('模拟支付失败，可在截止前重试')
      else {
        dialog.value=false
        if(res.status==='SUCCESS') ElMessage.success('模拟支付成功，预约已生效')
        else ElMessage.warning('支付单已关闭，请重新预约')
      }
    } else {
      const res=await api<{status:string}>('/reservations/'+o.reservationNo+'/cancel',{},'PUT')
      dialog.value=false
      ElMessage.success(res.status==='EXPIRED'?'预约已超时':'已取消预约')
    }
  } catch(e){fail(e);dialog.value=false}
  finally{await load();busy.value=false}
}
</script>
<template>
  <div class="heading">
    <h1>我的预约</h1>
    <button class="outline" @click="load" :disabled="loading"><RefreshCw :size="16"/>刷新</button>
  </div>
  <div class="categories" role="group" aria-label="预约状态"><button v-for="t in ['全部','待支付','已预约','已取消','已超时']" :key="t" :class="{active:tab===t}" :aria-pressed="tab===t" @click="tab=t">{{t}}</button></div>
  <div v-if="!visible.length" class="empty"><Ticket :size="36"/>{{failed?'加载失败，请刷新':loading?'正在查询…':'暂无相关预约'}}<RouterLink to="/">去选场地 →</RouterLink></div>
  <article class="row" v-for="o in visible" :key="o.reservationNo">
    <img :src="venueImage(o.image)" alt="">
    <div class="details"><h3>{{o.name}}<span class="tag" :class="o.status">{{statusLabel[o.status]}}</span></h3>
      <p><CalendarDays :size="15"/>{{o.start.slice(0,10)}}　{{hour(o.start)}} – {{hour(o.endTime)}}</p>
      <p><MapPin :size="15"/>{{o.location}}</p>
      <small>预约号 {{o.reservationNo}}</small>
      <p v-if="o.status==='CONFIRMED'">{{o.cancelMinutes?'至少提前 '+o.cancelMinutes+' 分钟取消':'可在开场前取消'}}</p>
    </div>
    <div class="actions">
      <b>{{yuan(o.amount!)}} <small>{{paymentHint(o)}}</small></b>
      <div>
        <button v-if="o.status==='CANCELLED'" class="outline" @click="open(o,'receipt')">{{o.refundNo?'退款详情':'取消详情'}}</button>
        <button v-if="o.status==='PENDING_PAYMENT'||(o.status==='CONFIRMED'&&canCancel(o))" class="outline" @click="open(o,'cancel')">取消预约</button>
        <button v-if="o.status==='PENDING_PAYMENT'" class="primary" :disabled="timeLeft(o)==='已到期'" @click="open(o,'pay')">去支付</button>
        <small v-if="o.status==='CONFIRMED'&&!canCancel(o)">已过自主取消时间</small>
      </div>
    </div>
  </article>
  <ElDialog v-model="dialog" :title="mode==='pay'?'模拟支付':mode==='receipt'?(chosen?.refundNo?'退款详情':'取消详情'):'取消预约'" width="420px" class="dialog" align-center>
    <template v-if="chosen">
      <h3>{{chosen.name}}</h3><p>{{chosen.start.slice(0,10)}}　{{hour(chosen.start)}} – {{hour(chosen.endTime)}}</p>
      <template v-if="mode==='pay'">
        <h2>{{yuan(chosen.amount!)}}</h2><p>剩余 {{timeLeft(chosen)}} · 仅用于演示，不会实际扣款。</p>
        <button class="primary wide" @click="submit()" :disabled="busy">模拟支付成功</button>
        <button class="outline wide" @click="submit(false)" :disabled="busy">模拟支付失败</button>
      </template>
      <template v-else-if="mode==='receipt'">
        <p>取消原因　{{chosen.cancelReason || '未记录'}}</p>
        <p>预约号　{{chosen.reservationNo}}</p>
        <template v-if="chosen.refundNo || chosen.paymentStatus==='SUCCESS'">
          <p>原收款　{{yuan(chosen.amount!)}} · {{paymentHint(chosen)}}</p>
          <p>支付单号　{{chosen.paymentNo}}</p>
        </template>
        <template v-if="chosen.refundNo">
          <p>退款单号　{{chosen.refundNo}}</p>
          <p>退款金额　{{yuan(chosen.refundAmount!)}}</p>
          <p v-if="chosen.refundedAt">模拟到账时间　{{chosen.refundedAt.replace('T',' ')}}</p>
          <p v-else>场地已释放，待管理员处理。可刷新查看进度。</p>
          <button class="outline wide" :disabled="loading" @click="load">刷新进度</button>
        </template>
      </template>
      <template v-else>
        <p>取消后将释放时段。{{chosen.paymentStatus==='SUCCESS'?'本次将全额模拟退款 '+yuan(chosen.amount!)+'。':''}}</p>
        <button class="primary wide" :disabled="busy" @click="submit()">确认取消</button>
      </template>
    </template>
  </ElDialog>
</template>
