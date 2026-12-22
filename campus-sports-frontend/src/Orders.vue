<script setup lang="ts">
import { ref, computed, nextTick, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { signIn, checkinError } from './checkin'
import { bookingLabels, bookingStatus, category, windowLabel } from './bookingStatus'
import ReviewDialog from './ReviewDialog.vue'
import StudentReceiptDialog from './StudentReceiptDialog.vue'
import { ElDialog, ElMessage } from 'element-plus'
import { CalendarDays, Clock3, RefreshCw, MapPin, Ticket } from 'lucide-vue-next'
import { type Order, api, fail, hour, localTime, refundLabels, useSession, yuan, venueImage } from './api'

function paymentHint(o:Order) {
  if (o.refundStatus) return refundLabels[o.refundStatus]
  if (o.paymentStatus==='SUCCESS') return o.status==='CANCELLED'?'已支付，不退款':'已支付'
  return o.status==='PENDING_PAYMENT'?'剩余 '+timeLeft(o):''
}
const route=useRoute()
const receiptNo = ref(typeof route.query.no==='string'?route.query.no:''), reviewNo = ref('')
const tabs = ['全部','待支付','即将到场','进行中','历史订单']
const history = ['VERIFY','COMPLETED','NO_SHOW','CANCELLED','EXPIRED','ARCHIVED']
const filter = ref('')
const justSigned = ref('')
const locating = ref(''), problem = ref<{no:string; message:string}>()
let disposed=false
const session=useSession(), items=ref<Order[]>([]), tab=ref('全部'), chosen=ref<Order>()
const review = computed(() => items.value.find(o => o.reservationNo === reviewNo.value))
const receipt = computed(() => items.value.find(o => o.reservationNo === receiptNo.value))
const loading=ref(false), busy=ref(false), dialog=ref(false), failed=ref(false)
const now=ref(Date.now()), mode=ref<'pay'|'cancel'>('pay')
const clock=computed(()=>now.value+session.offset)
const displayStatus=(o:Order)=>bookingStatus(o,clock.value)
const recent=(order:Order)=>order.reservationNo===justSigned.value && displayStatus(order)==='CHECKED_IN'
const checkinRank:Record<string,number>={CHECKIN_DUE:0,CHECKIN_LATE:1}
const visible=computed(()=>items.value.filter(o=>{
  if(tab.value==='全部') return true
  return category(o,clock.value)===tab.value && (tab.value!=='历史订单'||!filter.value||displayStatus(o)===filter.value)
}).sort((a,b)=>{
  if (recent(a)!==recent(b)) return recent(a)?-1:1
  const group=category(a,clock.value)
  const priority=tabs.indexOf(group)-tabs.indexOf(category(b,clock.value))
  if(priority) return priority
  if(group==='即将到场' || group==='进行中') {
    const rank=(o:Order)=>checkinRank[displayStatus(o)] ?? 2
    if(rank(a)!==rank(b)) return rank(a)-rank(b)
  }
  if(group==='历史订单') return b.endTime.localeCompare(a.endTime)
  return (a.expireTime && group==='待支付'?a.expireTime:a.start).localeCompare(b.expireTime && group==='待支付'?b.expireTime:b.start)
}))
function canCancel(o:Order) {
  const untilStart=localTime(o.start)-clock.value
  return !o.checkinTime && untilStart>0 && untilStart>=o.cancelMinutes*60000
}
function remaining(o:Order) {
  if (clock.value<localTime(o.start)) return '已签到，请按时入场'
  const minutes=Math.ceil((localTime(o.endTime)-clock.value)/60000)
  return minutes>0 ? '剩余 '+minutes+' 分钟' : '正在结单'
}
function timeLeft(o:Order){
  const seconds=Math.ceil((localTime(o.expireTime!)-now.value-session.offset)/1000)
  return seconds>0 ? Math.floor(seconds/60)+':'+String(seconds%60).padStart(2,'0') : '已到期'
}
let loadedAt = 0
let sequence=0
async function load(){
  const id=++sequence
  loading.value=true
  try {
    const {items:orders,now:serverTime}=await api<{items:Order[]; now:string}>('/reservations/mine')
    if (id!==sequence) return
    now.value=Date.now()
    loadedAt=now.value
    session.offset=localTime(serverTime)-now.value
    items.value=orders
    failed.value=false
    if(dialog.value && chosen.value) {
      const latest=orders.find(o=>o.reservationNo===chosen.value?.reservationNo)
      if (!latest || latest.status!==chosen.value.status || latest.checkinTime) {
        dialog.value=false
        ElMessage.warning('预约状态已变化，请重新核对订单')
      } else if (mode.value==='pay') {
        // 每次失败都会生成新支付单。取消弹窗仍保留打开时的确认信息。
        chosen.value=latest
      }
    }
  } catch(e){
    if(id===sequence){
      failed.value=true
      dialog.value=false
      fail(e)
    }
  } finally{if(id===sequence) loading.value=false}
}
function focus() {
  if (!loading.value && !busy.value && !dialog.value && !document.hidden) load()
}
onMounted(()=>{load(); window.addEventListener('focus',focus)})
const ticker=setInterval(()=>{
  now.value=Date.now()
  if (document.hidden || loading.value || busy.value || failed.value || dialog.value || reviewNo.value) return
  const due = items.value.some(o => o.status==='PENDING_PAYMENT' && timeLeft(o)==='已到期')
  const finishing = now.value-loadedAt>=5000 && items.value.some(o =>
    o.status==='CONFIRMED' && o.checkinTime && localTime(o.endTime)<=now.value+session.offset)
  const active=now.value-loadedAt>=15000 && items.value.some(o=>o.status==='CONFIRMED' &&
    localTime(o.start)-clock.value<=15*60000 && clock.value-localTime(o.endTime)<60*60000)
  if (due || finishing || active) load()
},1000)
onUnmounted(()=>{disposed=true;clearInterval(ticker);window.removeEventListener('focus',focus)})
async function checkIn(o:Order) {
  if (busy.value) return
  const no=o.reservationNo
  locating.value=no
  busy.value=true
  problem.value=undefined
  try {
    const receipt=await signIn(o,()=>!disposed)
    if (!receipt) return
    Object.assign(o,receipt)
    justSigned.value=no
    if (tab.value!=='全部') tab.value=category(o,clock.value)
    await nextTick()
    document.getElementById('order-'+no)?.scrollIntoView({block:'nearest'})
    api<number>('/notices/unread').then(n=>{ if(!disposed) session.unread=n }).catch(()=>{})
  } catch(e) {
    problem.value={no,message:checkinError(e)}
  } finally {
    if (!disposed) await load()
    locating.value=''
    busy.value=false
  }
}
function open(o:Order,action:'pay'|'cancel'){
  chosen.value=o;mode.value=action;dialog.value=true
}
async function submit(success=true){
  const o=chosen.value
  if (!o || busy.value) return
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
      const res=await api<{status:string; refundStatus?:string; alreadyCancelled:boolean}>(
        '/reservations/'+o.reservationNo+'/cancel',{expectedStatus:o.status},'PUT')
      dialog.value=false
      const result=res.alreadyCancelled?'预约此前已取消':'已取消预约'
      if(res.status==='EXPIRED') ElMessage.warning('预约已超时')
      else if(res.refundStatus==='NONE') ElMessage.warning(result+'，已支付，不退款，请查看取消详情')
      else if(res.refundStatus==='PENDING' || res.refundStatus==='FAILED') ElMessage.warning(result+'，'+refundLabels[res.refundStatus])
      else ElMessage.success(res.refundStatus==='SUCCESS'?result+'，已全额模拟退款':result)
    }
  } catch(e){fail(e);dialog.value=false}
  finally{await load();busy.value=false}
}
</script>
<template>
  <div class="heading">
    <h1>我的预约</h1>
    <button class="outline" @click="load" :disabled="loading || busy"><RefreshCw :size="16"/>刷新</button>
  </div>
  <section class="record-panel reservations">
    <div class="record-tabs" role="group" aria-label="预约状态">
      <button v-for="t in tabs" :key="t" :aria-pressed="tab===t" @click="tab=t;justSigned=''">{{t}}</button>
    </div>
    <div v-if="tab==='历史订单'" class="history">
      <select aria-label="筛选历史订单" v-model="filter">
        <option value="">全部状态</option>
        <option v-for="state in history" :key="state" :value="state">{{bookingLabels[state]}}</option>
      </select>
    </div>
    <div v-if="!visible.length" class="empty"><Ticket :size="36"/>{{failed?'加载失败，请刷新':loading?'正在查询…':'暂无相关预约'}}<RouterLink to="/">去选场地 →</RouterLink></div>
    <article class="row booking-row" :id="'order-'+o.reservationNo" v-for="o in visible" :key="o.reservationNo">
      <img :src="venueImage(o.image)" alt="" loading="lazy">
      <div class="details">
        <h3>{{o.name}}<span class="tag" :class="displayStatus(o)">{{bookingLabels[displayStatus(o)]}}</span></h3>
        <p class="when"><CalendarDays :size="15"/>{{o.start.slice(0,10)}}　{{hour(o.start)}} – {{hour(o.endTime)}}</p>
        <p v-if="['PENDING_PAYMENT','CONFIRMED','CHECKIN_DUE'].includes(displayStatus(o))"><MapPin :size="15"/>{{o.location}}</p>
        <p v-else-if="displayStatus(o)==='CHECKED_IN'" class="returned">{{remaining(o)}}</p>
        <p v-else-if="displayStatus(o)==='VERIFY'">场次已结束，未查到签到记录，无需再次签到</p>
        <p v-else-if="o.rating" class="stars">{{'★'.repeat(o.rating)}}{{'☆'.repeat(5-o.rating)}}</p>
        <p v-else-if="o.cancelReason && o.cancelReason!=='学生取消'" class="cancel-reason">{{o.cancelReason}}</p>
        <p v-if="displayStatus(o)==='CONFIRMED'">定位签到　{{windowLabel(o)}}</p>
        <p v-if="displayStatus(o)==='CHECKIN_LATE'" class="issue">自助签到已截止，场次结束前可联系工作人员补签</p>
        <template v-if="displayStatus(o)==='CHECKIN_DUE'">
          <p v-if="!o.checkinRadius">暂未开放定位签到，请到场后找工作人员补签</p>
          <p v-else-if="problem?.no===o.reservationNo" class="issue" role="alert">{{problem.message}}。也可请现场工作人员补签。</p>
          <p v-else>{{(o.checkinDeadline||o.endTime).slice(11,16)}} 前签到 · 场地 {{o.checkinRadius}} 米内</p>
        </template>
      </div>
      <div class="actions">
        <div class="amount" v-if="['PENDING_PAYMENT','CONFIRMED','CHECKIN_DUE'].includes(displayStatus(o)) || o.refundNo || (o.status==='CANCELLED' && o.paymentStatus==='SUCCESS')">
          <b>{{yuan(o.refundAmount ?? o.amount!)}}</b>
          <small v-if="paymentHint(o)" :class="{timer:o.status==='PENDING_PAYMENT',returned:o.refundStatus==='SUCCESS'}">{{paymentHint(o)}}</small>
        </div>
        <div>
          <button class="more" :disabled="busy" @click="receiptNo=o.reservationNo">{{o.refundNo?'退款详情':o.status==='CANCELLED'?'取消详情':'订单详情'}}</button>
          <button v-if="o.status==='COMPLETED'" :class="o.rating?'outline':'primary'" @click="reviewNo=o.reservationNo">{{o.rating?'查看评价':'评价场地'}}</button>
          <button v-if="o.status==='PENDING_PAYMENT'||(o.status==='CONFIRMED'&&canCancel(o))" class="outline" :disabled="busy" @click="open(o,'cancel')">取消预约</button>
          <button v-if="session.demoPayment && o.status==='PENDING_PAYMENT'" class="primary" :disabled="busy || loading || failed || timeLeft(o)==='已到期'" @click="open(o,'pay')">去支付</button>
          <button v-if="displayStatus(o)==='CHECKIN_DUE' && o.checkinRadius" class="primary" :disabled="busy" @click="checkIn(o)">
            {{locating===o.reservationNo?'定位中…':problem?.no===o.reservationNo?'重试签到':'立即签到'}}
          </button>
        </div>
      </div>
    </article>
  </section>
  <ReviewDialog v-if="review" :order="review" @refresh="load" @close="reviewNo=''"/>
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
.record-tabs button { flex-shrink:0; }
.booking-row { scroll-margin-top:112px; margin:0; border:0; border-radius:0; box-shadow:none; padding:20px 24px; }
.booking-row+.booking-row { border-top:1px solid var(--line); }
.booking-row img { width:132px; height:94px; border-radius:9px; }
.booking-row .when { color:var(--text); font-weight:500; font-variant-numeric:tabular-nums; }
.details p+p { margin-top:3px; font-size:13px; }
.details .cancel-reason { display:block; text-overflow:ellipsis; overflow:hidden; white-space:nowrap; }
.history { display:flex; justify-content:flex-end; padding:12px 20px 0; }
.history select { font:inherit; font-size:14px; padding:7px; background:white; border:1px solid var(--line); border-radius:8px; }
.stars { color:#ac6300; letter-spacing:2px; }
.actions .more { color:var(--muted); font-size:14px; padding:0; min-height:36px; }
.actions .more:hover { color:var(--accent); }
.actions div:only-child { margin:0; }
.actions .amount { margin:0; flex-wrap:wrap; gap:6px 10px; }
.actions b { color:var(--text); }
.timer { color:var(--accent); font-weight:600; }
.details .issue { color:#a43c18; max-width:36em; white-space:normal; }
.returned { color:#146c4c; }
@media(max-width:740px) {
  .booking-row { padding:16px; }
  .actions { border-top:1px dashed var(--line); padding-top:12px; }
  .actions div:last-child { margin-left:auto; }
  .actions div:only-child { margin-top:0; }
  .actions div { flex-wrap:wrap; gap:7px; }
  .actions button { font-size:13px; padding-inline:9px; }
}
@media(max-width:390px) {
  .record-footer button { padding-inline:10px; }
}
</style>
