<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { RotateCcw, Ban, CircleAlert, CheckCircle2 } from 'lucide-vue-next'
import { api, fail, hour, venueImage, useSession } from './api'
import { actions, orderLabels, payments, price, refunds, stamp, type OrderDetail } from './orderAdmin'

const props = defineProps<{no:string; verify?:boolean}>()
const session=useSession()
const emit = defineEmits<{close:[]; changed:[]}>()
const visible = ref(true), busy = ref(false), loading = ref(true)
const detail = ref<OrderDetail>(), order = computed(()=>detail.value?.order)
const mode = ref<'view'|'cancel'|'retry'|'verify'|'correct'>('view')
const result = ref('')
const attendanceAction = computed(() => detail.value?.canManageAttendance && order.value?.attendance)
const canCheckin = computed(()=>attendanceAction.value==='CHECKIN_DUE' || attendanceAction.value==='CHECKIN_LATE')
const reason = ref(''), refund = ref(''), simulateFailure = ref(false)
const paid = computed(()=>order.value?.paymentStatus==='SUCCESS' && order.value.status==='CONFIRMED')
const url = '/admin/orders/'+encodeURIComponent(props.no)

async function load() {
  loading.value=true
  try { detail.value=await api<OrderDetail>(url) }
  catch(e){ detail.value=undefined; fail(e); visible.value=false; emit('changed') }
  finally { loading.value=false }
}
onMounted(async () => {
  await load()
  if (props.verify && attendanceAction.value==='VERIFY') mode.value='verify'
})
function start(action:'cancel'|'retry') {
  mode.value=action
  reason.value=''
  refund.value=paid.value?'':'NONE'
  simulateFailure.value=false
}
async function submit() {
  const o = order.value
  if (!o || busy.value) return
  busy.value=true
  try {
    if (mode.value==='correct') {
      await api('/admin/reservations/'+props.no+'/correction',{expectedStatus:o.status,reason:reason.value},'PUT')
      ElMessage.success('已更正履约结果并通知学生')
    } else if (mode.value==='verify') {
      await api('/admin/reservations/'+props.no+'/attendance',{result:result.value},'PUT')
      ElMessage.success(result.value==='COMPLETED'?'已核实到场，预约已完成':'已标记为爽约')
    } else if (mode.value==='view' && canCheckin.value) {
      const receipt=await api<{checkinMethod:string}>('/admin/reservations/'+props.no+'/checkin',{},'PUT')
      ElMessage.success(receipt.checkinMethod==='LOCATION'?'学生已定位签到':'已补签，场次结束后自动完成')
      visible.value=false
    } else if (mode.value==='retry') {
      await api('/admin/refunds/'+o.refundNo+'/retry',{},'PUT')
      ElMessage.success('已按原退款单全额模拟退款')
    } else if (mode.value==='cancel') {
      const result=await api<{status:string; refundStatus?:string; alreadyCancelled:boolean}>(url+'/cancel',{
        expectedStatus:o.status, reason:reason.value, refund:refund.value,
        simulateFailure:refund.value==='FULL' && simulateFailure.value
      },'PUT')
      if (result.status==='EXPIRED') ElMessage.warning('预约已超时')
      else if (result.alreadyCancelled) ElMessage.warning('预约此前已取消，请核对订单中的实际款项处理结果')
      else if (result.refundStatus==='NONE') ElMessage.success('预约已取消，保留收款，不退款')
      else if (result.refundStatus==='FAILED' || result.refundStatus==='PENDING') ElMessage.warning('已释放场地，退款待处理')
      else ElMessage.success(result.refundStatus==='SUCCESS'?'预约已取消，已全额模拟退款':'预约已取消')
    }
  } catch(e) { fail(e) }
  finally {
    mode.value='view'
    if (visible.value) await load()
    busy.value=false
    emit('changed')
  }
}
</script>

<template>
  <ElDialog v-model="visible" class="dialog" width="570px" align-center :close-on-click-modal="false"
    :show-close="!busy" :close-on-press-escape="!busy" @closed="emit('close')"
    :title="mode==='cancel'?'人工取消预约':mode==='retry'?'核对退款':mode==='correct'?'更正履约结果':mode==='verify'?'核实到场情况':'订单详情'">
    <div v-if="loading" class="empty">加载中…</div>
    <div v-else-if="detail && order" class="order-info">
      <div class="intro">
        <img :src="venueImage(order.image)" alt="">
        <div><strong>{{order.name}}</strong><span class="tag" :class="order.attendance || order.status">{{orderLabels[order.attendance || order.status]}}</span>
          <div>{{order.startTime.slice(0,10)}}　{{hour(order.startTime)}} – {{hour(order.endTime)}}</div></div>
        <b v-if="order.amount!=null && !order.refundNo">{{price(order.amount)}}</b>
      </div>
      <dl class="record-fields">
        <dt>下单地点</dt><dd>{{order.location || "原址未记录，请核实"}}</dd>
        <dt>预约人</dt><dd>{{order.student}} <small>{{order.username}}</small></dd>
        <template v-if="mode==='cancel'"><dt>预约号</dt><dd class="serial">{{order.reservationNo}}</dd></template>
        <template v-if="order.checkinTime">
          <dt>{{order.checkinMethod==='LOCATION'?'定位签到':'人工登记'}}</dt>
          <dd>{{stamp(order.checkinTime)}}<span v-if="order.distanceMeters!=null"> · 距场地中心约 {{order.distanceMeters}} 米</span></dd>
        </template>
        <template v-if="order.expireTime && order.status==='PENDING_PAYMENT'">
          <dt>支付截止</dt><dd>{{stamp(order.expireTime)}}</dd>
        </template>
        <template v-if="order.paymentStatus==='SUCCESS' && order.status==='CONFIRMED'">
          <dt>款项状态</dt><dd>已支付</dd>
        </template>
        <template v-if="order.cancelReason"><dt>取消原因</dt><dd>{{order.cancelReason}}</dd></template>
        <template v-if="order.status==='CANCELLED' && order.paymentStatus==='SUCCESS'">
          <dt>款项处理</dt><dd>已收款，不退款</dd>
        </template>
      </dl>
      <form v-if="mode==='correct'" @submit.prevent="submit">
        <h4>{{order.status==='COMPLETED'?'已完成 → 已爽约':'已爽约 → 已完成'}}</h4>
        <textarea v-model.trim="reason" rows="3" maxlength="255" required placeholder="填写更正原因，学生可见" aria-label="更正原因"></textarea>
        <p>保留原始记录并通知学生。更正为爽约后隐藏原评价，恢复完成后按原可见范围重新展示，收退款记录不变。</p>
        <footer><button class="outline" type="button" :disabled="busy" @click="mode='view'">返回</button>
          <button class="primary" :disabled="busy || !reason">确认更正</button></footer>
      </form>
      <form v-else-if="mode==='verify'" @submit.prevent="submit">
        <h4>场次已结束，未查到签到记录</h4>
        <label><input type="radio" v-model="result" value="COMPLETED" required :disabled="busy">已到场，完成预约</label>
        <label><input type="radio" v-model="result" value="NO_SHOW" required :disabled="busy">未到场，标记爽约</label>
        <p>请先核对现场记录。提交后仅系统管理员可更正。</p>
        <footer><button type="button" class="outline" :disabled="busy" @click="mode='view'">返回</button>
          <button class="primary" :disabled="busy || !result">确认核实结果</button></footer>
      </form>
      <form v-else-if="mode==='cancel'" @submit.prevent="submit">
        <h4>取消原因</h4>
        <textarea aria-label="取消原因" rows="3" maxlength="255" required placeholder="请填写原因，学生可见" v-model.trim="reason"></textarea>
        <template v-if="paid">
          <h4>款项处理</h4>
          <label><input type="radio" v-model="refund" value="FULL" required>全额退款 {{price(order.amount!)}}</label>
          <label><input type="radio" v-model="refund" value="NONE" required>不退款</label>
          <label v-if="detail.demo && refund==='FULL'" class="demo"><input type="checkbox" v-model="simulateFailure">演示模拟退款失败，稍后手动重试</label>
        </template>
        <p>确认后立即释放时段，无法撤销。{{paid && refund==='NONE'?'原收款将保留，不会生成退款单。':order.status==='PENDING_PAYMENT'?'待支付单将一并关闭。':''}}</p>
        <footer><button class="outline" type="button" :disabled="busy" @click="mode='view'">返回</button>
          <button class="primary" :disabled="busy || !reason || !refund">确认取消预约</button></footer>
      </form>
      <template v-else>
        <div v-if="order.refundNo" class="record-result" :class="order.refundStatus==='SUCCESS'?'success':'warning'">
          <CheckCircle2 v-if="order.refundStatus==='SUCCESS'" :size="20"/><CircleAlert v-else :size="20"/>
          {{refunds[order.refundStatus!]}}<strong>{{price(order.refundAmount!)}}</strong>
        </div>
        <details :key="mode" :open="mode==='retry'" class="record-fold">
          <summary>{{order.refundNo?'订单与退款凭证':'订单信息'}}</summary>
          <dl class="record-fields">
            <dt>预约号</dt><dd class="serial">{{order.reservationNo}}</dd>
            <dt>下单时间</dt><dd>{{stamp(order.createdAt)}}</dd>
            <template v-if="order.refundNo">
              <dt>原收款</dt><dd>{{price(order.amount!)}}</dd>
              <dt>退款单号</dt><dd class="serial">{{order.refundNo}}</dd>
              <dt>原支付单号</dt><dd class="serial">{{order.paymentNo}}</dd>
              <dt>登记时间</dt><dd>{{stamp(order.refundCreatedAt)}}</dd>
              <template v-if="order.refundedAt"><dt>到账时间</dt><dd>{{stamp(order.refundedAt)}}</dd></template>
              <template v-if="order.refundReason && order.refundReason!==order.cancelReason"><dt>退款原因</dt><dd>{{order.refundReason}}</dd></template>
            </template>
          </dl>
        </details>
        <details v-if="mode==='view' && detail.payments?.length" class="record-fold">
          <summary>支付记录 · {{detail.payments.length}} 笔</summary>
          <article v-for="p in detail.payments" :key="p.paymentNo">
            <div><strong>{{payments[p.status]}}　{{price(p.amount)}}</strong>
              <small>{{p.paidAt?'收款':'更新'}}于 {{stamp(p.paidAt || p.updatedAt || p.createdAt)}}</small></div>
            <small>支付单号　{{p.paymentNo}}</small>
          </article>
        </details>
        <template v-if="mode==='retry'">
          <p>将按原退款单全额模拟退款，预约保持已取消。请核对金额与原支付单号。</p>
          <footer><button class="outline" :disabled="busy" @click="mode='view'">返回</button>
            <button class="primary" :disabled="busy" @click="submit">确认重试退款</button></footer>
        </template>
        <template v-else>
          <details v-if="detail.events.length" class="record-fold">
            <summary>操作记录 · {{detail.events.length}} 条</summary>
            <div v-for="(event,i) in detail.events" :key="i" class="event" :class="{failed:event.action.endsWith('FAILED')}">
              <span>{{actions[event.action]}}<small v-if="event.reason" class="why">{{event.reason}}</small></span><small>{{event.actor || '系统'}}</small><small>{{stamp(event.occurredAt)}}</small>
            </div>
          </details>
          <footer v-if="session.user?.role==='ADMIN' && detail.canManageAttendance && ['COMPLETED','NO_SHOW'].includes(order.status)">
            <button class="outline alert" @click="reason='';mode='correct'">更正履约结果</button>
          </footer>
          <footer v-else-if="detail.canCancel || detail.canRetry || canCheckin || attendanceAction==='VERIFY'">
            <button class="primary" v-if="canCheckin" :disabled="busy" @click="submit"><CheckCircle2 :size="16"/>确认到场并补签</button>
            <button class="primary" v-if="attendanceAction==='VERIFY'" :disabled="busy" @click="result=''; mode='verify'">核实到场情况</button>
            <button class="outline alert" v-if="detail.canCancel" @click="start('cancel')"><Ban :size="16"/>人工取消</button>
            <button class="primary" v-if="detail.canRetry" @click="start('retry')"><RotateCcw :size="16"/>重试退款</button>
          </footer>
        </template>
      </template>
    </div>
  </ElDialog>
</template>

<style scoped>
.order-info { font-variant-numeric:tabular-nums; }
.intro,article div,footer,label { display:flex; align-items:center; gap:12px; flex-wrap:wrap; }
.intro { padding:14px; border-radius:9px; background:var(--soft); }
.intro img { width:72px; height:52px; object-fit:cover; border-radius:6px; }
.intro>div { flex:1; min-width:145px; }
.intro strong,.intro b { font-size:16px; }
.intro b { font-size:19px; }
.alert { color:var(--accent); }
.record-result { margin-bottom:16px; }
.record-fold[open] { padding-bottom:10px; }
.record-fold .record-fields { margin-bottom:4px; }
form { border-top:1px solid var(--line); padding-top:14px; margin-top:14px; }
h4 { font-size:15px; margin-bottom:8px; }
article { margin:6px 0; padding:10px 12px; background:var(--soft); border-radius:6px; }
article div { justify-content:space-between; gap:2px 12px; }
.event { display:grid; grid-template-columns:1fr 25% auto; gap:10px; padding:5px 0; }
.why { display:block; padding-left:17px; overflow-wrap:anywhere; }
.event span::before { content:''; display:inline-block; margin:0 10px 2px 0; width:7px; height:7px; border-radius:50%; background:#229077; }
.failed span::before { background:var(--action); }
footer { justify-content:flex-end; margin-top:6px; border-top:1px solid var(--line); padding-top:14px; position:sticky; bottom:0; background:white; }
label { display:inline-flex; margin:0 18px 8px 0; gap:4px; cursor:pointer; }
.demo { display:flex; font-size:13px; color:var(--muted); }
textarea { width:100%; font:inherit; padding:10px; border-radius:6px; border:1px solid var(--control-line); resize:vertical; margin-bottom:12px; }
input { accent-color:var(--accent); }
@media(max-width:540px) {
  .intro img { display:none; }
  .event { grid-template-columns:1fr auto; gap:0 6px; text-align:left; }
  .event small:last-child { grid-column:1/-1; padding-left:17px; }
  .event small:nth-child(2) { max-width:110px; }
  small,dl { font-size:12px; }
  dl { column-gap:8px; }
}
</style>
