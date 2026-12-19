<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import StudentReceiptDialog from './StudentReceiptDialog.vue'
import { ElDialog, ElMessage } from 'element-plus'
import { CalendarDays, Clock3, RefreshCw, MapPin, Ticket } from 'lucide-vue-next'
import { type Order, api, fail, hour, localTime, refundLabels, statusLabel, useSession, yuan, venueImage } from './api'

function paymentHint(o:Order) {
  if (o.refundStatus) return refundLabels[o.refundStatus]
  if (o.paymentStatus==='SUCCESS') return o.status==='CANCELLED'?'已支付，不退款':'已支付'
  return o.status==='PENDING_PAYMENT'?'剩余 '+timeLeft(o):''
}
const receiptNo = ref('')
const session=useSession(), items=ref<Order[]>([]), tab=ref('全部'), chosen=ref<Order>()
const receipt = computed(() => items.value.find(o => o.reservationNo === receiptNo.value))
const loading=ref(false), busy=ref(false), dialog=ref(false), failed=ref(false)
const now=ref(Date.now()), mode=ref<'pay'|'cancel'>('pay')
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
    now.value=Date.now()
    session.offset=localTime(clock.now)-now.value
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
function open(o:Order,action:'pay'|'cancel'){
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
  <section class="record-panel reservations">
    <div class="record-tabs" role="group" aria-label="预约状态">
      <button v-for="t in ['全部','待支付','已预约','已取消','已超时']" :key="t" :aria-pressed="tab===t" @click="tab=t">{{t}}</button>
    </div>
    <div v-if="!visible.length" class="empty"><Ticket :size="36"/>{{failed?'加载失败，请刷新':loading?'正在查询…':'暂无相关预约'}}<RouterLink to="/">去选场地 →</RouterLink></div>
    <article class="row booking-row" v-for="o in visible" :key="o.reservationNo">
      <img :src="venueImage(o.image)" alt="" loading="lazy">
      <div class="details">
        <h3>{{o.name}}<span class="tag" :class="o.status">{{statusLabel[o.status]}}</span></h3>
        <p class="when"><CalendarDays :size="15"/>{{o.start.slice(0,10)}}　{{hour(o.start)}} – {{hour(o.endTime)}}</p>
        <p v-if="o.status==='PENDING_PAYMENT'||o.status==='CONFIRMED'"><MapPin :size="15"/>{{o.location}}</p>
        <p v-else-if="o.cancelReason && o.cancelReason!=='学生取消'" class="cancel-reason">{{o.cancelReason}}</p>
        <details v-if="o.status!=='CANCELLED'" class="reference">
          <summary>预约信息</summary>
          <small>预约号 <span>{{o.reservationNo}}</span></small>
          <small v-if="o.status==='CONFIRMED'">{{o.cancelMinutes?'至少提前 '+o.cancelMinutes+' 分钟取消':'可在开场前取消'}}</small>
        </details>
      </div>
      <div v-if="o.status!=='EXPIRED'" class="actions">
        <div v-if="o.status!=='CANCELLED' || o.refundNo || o.paymentStatus==='SUCCESS'" class="amount">
          <b>{{yuan(o.refundAmount ?? o.amount!)}}</b>
          <small v-if="paymentHint(o)" :class="{timer:o.status==='PENDING_PAYMENT',returned:o.refundStatus==='SUCCESS'}">{{paymentHint(o)}}</small>
        </div>
        <div>
          <button v-if="o.status==='CANCELLED'" class="outline" @click="receiptNo=o.reservationNo">{{o.refundNo?'退款详情':'取消详情'}}</button>
          <button v-if="o.status==='PENDING_PAYMENT'||(o.status==='CONFIRMED'&&canCancel(o))" class="outline" @click="open(o,'cancel')">取消预约</button>
          <button v-if="o.status==='PENDING_PAYMENT'" class="primary" :disabled="timeLeft(o)==='已到期'" @click="open(o,'pay')">去支付</button>
          <small v-if="o.status==='CONFIRMED'&&!canCancel(o)">已过自主取消时间</small>
        </div>
      </div>
    </article>
  </section>
  <StudentReceiptDialog v-if="receipt" :order="receipt" :loading="loading" @refresh="load" @close="receiptNo=''"/>
  <ElDialog v-model="dialog" :title="mode==='pay'?'模拟支付':'取消预约'"
            width="450px" class="dialog" align-center destroy-on-close>
    <template v-if="chosen">
      <div v-if="mode==='pay'" class="record-result warning">
        <Clock3 :size="20"/>剩余 {{timeLeft(chosen)}}<strong>{{yuan(chosen.amount!)}}</strong>
      </div>
      <dl class="record-fields">
        <dt>场地</dt><dd><strong>{{chosen.name}}</strong></dd>
        <dt>预约时段</dt><dd>{{chosen.start.slice(0,10)}}　{{hour(chosen.start)}} – {{hour(chosen.endTime)}}</dd>
      </dl>
      <template v-if="mode==='pay'">
        <small>仅用于演示，不会实际扣款。</small>
        <div class="record-footer">
          <button class="outline" @click="submit(false)" :disabled="busy">模拟支付失败</button>
          <button class="primary" @click="submit()" :disabled="busy">模拟支付成功</button>
        </div>
      </template>
      <template v-else>
        <p>取消后将释放时段。{{chosen.paymentStatus==='SUCCESS'?'本次将全额模拟退款 '+yuan(chosen.amount!)+'。':''}}</p>
        <div class="record-footer">
          <button class="outline" :disabled="busy" @click="dialog=false">保留预约</button>
          <button class="primary" :disabled="busy" @click="submit()">确认取消</button>
        </div>
      </template>
    </template>
  </ElDialog>
</template>

<style scoped>
.booking-row { margin:0; border:0; border-radius:0; box-shadow:none; padding:20px 24px; }
.booking-row+.booking-row { border-top:1px solid var(--line); }
.booking-row img { width:132px; height:94px; border-radius:9px; }
.booking-row .when { color:var(--text); font-weight:500; font-variant-numeric:tabular-nums; }
.details p+p { margin-top:3px; font-size:13px; }
.details .cancel-reason { display:block; text-overflow:ellipsis; overflow:hidden; white-space:nowrap; }
.reference { color:var(--muted); font-size:13px; margin-top:8px; }
.reference summary { width:fit-content; cursor:pointer; }
.reference span { user-select:all; }
.actions .amount { margin:0; flex-wrap:wrap; gap:6px 10px; }
.actions b { color:var(--text); }
.timer { color:var(--accent); font-weight:600; }
.returned { color:#146c4c; }
@media(max-width:740px) {
  .booking-row { padding:16px; }
  .actions { border-top:1px dashed var(--line); padding-top:12px; }
  .actions div:last-child { margin-left:auto; }
  .actions div:only-child { margin-top:0; }
  .actions div { flex-wrap:wrap; }
}
@media(max-width:390px) {
  .record-footer button { padding-inline:10px; }
}
</style>
